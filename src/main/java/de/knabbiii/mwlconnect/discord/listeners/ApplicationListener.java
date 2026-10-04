package de.knabbiii.mwlconnect.discord.listeners;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import de.knabbiii.mwlconnect.utils.AccountHandler;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import me.truec0der.mwhitelist.util.UUIDUtil;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.textinput.TextInput;
import net.dv8tion.jda.api.components.textinput.TextInputStyle;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.modals.Modal;
import org.bukkit.Bukkit;
import org.jspecify.annotations.NonNull;

import java.awt.Color;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.time.Instant;

public class ApplicationListener extends ListenerAdapter {
    private static final String MODAL_ID = "application-modal";
    private static final String REJECT_MODAL_ID = "application-reject-modal";
    private final Messages messages;
    private final AccountHandler accountHandler;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public ApplicationListener(Messages messages, AccountHandler accountHandler) {
        this.messages = messages;
        this.accountHandler = accountHandler;
    }

    public boolean isApplicationEnabled() {
        return MWLConnect.getPlugin(MWLConnect.class).getDiscordConfig().getBoolean("application.enabled", true);
    }

    public int getMinAge() {
        return MWLConnect.getPlugin(MWLConnect.class).getDiscordConfig().getInt("application.min-age", 18);
    }

    @Override
    public void onButtonInteraction(@NonNull ButtonInteractionEvent e) {
        String componentId = e.getComponentId();

        if (componentId.startsWith("application-accept-")) {
            handleReviewDecision(e, true);
            return;
        }

        if (componentId.startsWith("application-reject-direct-")) {
            handleRejectDirect(e, componentId.substring("application-reject-direct-".length()));
            return;
        }

        if (componentId.startsWith("application-reject-reason-")) {
            String targetUserId = componentId.substring("application-reject-reason-".length());
            if (targetUserId.isBlank()) {
                return;
            }
            e.replyModal(buildRejectModal(targetUserId)).queue();
            return;
        }

        if (componentId.startsWith("application-reject-")) {
            String targetUserId = componentId.substring("application-reject-".length());
            if (targetUserId.isBlank()) {
                return;
            }
            e.replyModal(buildRejectModal(targetUserId)).queue();
            return;
        }

        if (!"application-open-modal".equals(componentId)) {
            return;
        }

        if (!isApplicationEnabled()) {
            e.reply(messages.get("discord.application.disabled")).setEphemeral(true).queue();
            return;
        }

        e.replyModal(buildApplicationModal()).queue();
    }

    @Override
    public void onModalInteraction(@NonNull ModalInteractionEvent e) {
        String modalId = e.getModalId();
        if (modalId.startsWith(REJECT_MODAL_ID + ":")) {
            handleRejectModal(e);
            return;
        }

        if (!MODAL_ID.equals(modalId)) {
            return;
        }

        if (!isApplicationEnabled()) {
            e.reply(messages.get("discord.application.disabled")).setEphemeral(true).queue();
            return;
        }

        if (e.getGuild() == null) {
            e.reply(messages.get("discord.application.guild_only")).setEphemeral(true).queue();
            return;
        }

        String ageText = e.getValue("age") == null ? "" : e.getValue("age").getAsString();
        String minecraftName = e.getValue("minecraftName") == null ? "" : e.getValue("minecraftName").getAsString();
        String applicationText = e.getValue("applicationText") == null ? "" : e.getValue("applicationText").getAsString();

        int age;
        try {
            age = Integer.parseInt(ageText.trim());
        } catch (NumberFormatException ex) {
            e.reply(messages.get("discord.application.invalid_age")).setEphemeral(true).queue();
            return;
        }

        String guildId = e.getGuild().getId();
        String userId = e.getUser().getId();

        if (hasApplied(guildId, userId)) {
            e.reply(messages.get("discord.application.already_applied")).setEphemeral(true).queue();
            return;
        }

        if (age < getMinAge()) {
            saveApplication(guildId, userId, minecraftName, age, applicationText, "too_young");
            e.reply(messages.get("discord.application.too_young")).setEphemeral(true).queue();
            e.getUser().openPrivateChannel()
                    .flatMap(channel -> channel.sendMessage(messages.get("discord.application.too_young_dm")))
                    .queue(null, ignored -> {});
            return;
        }

        saveApplication(guildId, userId, minecraftName, age, applicationText, "pending");
        e.reply(messages.get("discord.application.submitted")).setEphemeral(true).queue();

        TextChannel reviewChannel = e.getJDA().getGuildById(guildId) == null
                ? null
                : e.getJDA().getGuildById(guildId).getTextChannelById(getChannelId(guildId, "ReviewChannel"));

        if (reviewChannel != null) {
            reviewChannel.sendMessageEmbeds(buildReviewEmbed(e.getUser(), minecraftName, age, applicationText).build())
                    .setComponents(ActionRow.of(
                            Button.success("application-accept-" + userId, messages.get("discord.application.review.accept_button")),
                            Button.secondary("application-reject-direct-" + userId, messages.get("discord.application.review.reject_button")),
                            Button.danger("application-reject-reason-" + userId, messages.get("discord.application.review.reject_reason_button"))
                    ))
                    .queue(message -> setReviewMessageId(guildId, userId, message.getId()));
        }
    }

    @Override
    public void onSlashCommandInteraction(@NonNull SlashCommandInteractionEvent e) {
        if (!"unlock".equals(e.getName())) {
            return;
        }

        if (e.getGuild() == null) {
            e.reply(messages.get("discord.application.guild_only")).setEphemeral(true).queue();
            return;
        }

        var target = e.getOption("user");
        if (target == null || target.getAsUser() == null) {
            e.reply(messages.get("discord.application.unlock_missing_target")).setEphemeral(true).queue();
            return;
        }

        User applicant = target.getAsUser();
        removeApplicationRecord(e.getGuild().getId(), applicant.getId());
        e.reply(messages.get("discord.application.unlock_success", "user", applicant.getAsMention())).setEphemeral(true).queue();
    }

    private void handleReviewDecision(ButtonInteractionEvent e, boolean accepted) {
        String componentId = e.getComponentId();
        if (componentId == null || componentId.isBlank()) {
            return;
        }

        String prefix = accepted ? "application-accept-" : "application-reject-";
        if (!componentId.startsWith(prefix)) {
            return;
        }

        String targetUserId = componentId.substring(prefix.length());
        if (targetUserId.isBlank()) {
            return;
        }

        if (e.getGuild() == null) {
            return;
        }

        if (!accepted) {
            e.replyModal(buildRejectModal(targetUserId)).queue();
            return;
        }

        String guildId = e.getGuild().getId();
        e.getJDA().retrieveUserById(targetUserId).queue(
                target -> {
                    if (target == null) {
                        e.reply(messages.get("discord.application.review.user_not_found")).setEphemeral(true).queue();
                        return;
                    }

                    JsonObject app = getApplication(guildId, targetUserId);
                    String minecraftName = app != null && app.has("minecraftName") ? app.get("minecraftName").getAsString() : target.getName();
                    acceptApplication(guildId, targetUserId, minecraftName, e.getUser(), target, e);
                },
                failure -> e.reply(messages.get("discord.application.review.user_not_found")).setEphemeral(true).queue()
        );
    }

    private void handleRejectDirect(ButtonInteractionEvent e, String targetUserId) {
        if (targetUserId == null || targetUserId.isBlank() || e.getGuild() == null) {
            return;
        }

        String guildId = e.getGuild().getId();
        updateApplicationStatus(guildId, targetUserId, "rejected");
        deleteReviewMessage(guildId, targetUserId, e.getJDA());

        e.getJDA().retrieveUserById(targetUserId).queue(
                target -> {
                    target.openPrivateChannel()
                            .flatMap(channel -> channel.sendMessage(messages.get("discord.application.rejected_dm")))
                            .queue(null, ignored -> {});

                    logApplicationDecision(guildId, e.getUser(), targetUserId, false, null, e.getJDA());
                    e.reply(messages.get("discord.application.review.rejected")).setEphemeral(true).queue();
                },
                failure -> e.reply(messages.get("discord.application.review.user_not_found")).setEphemeral(true).queue()
        );
    }

    private void handleRejectModal(@NonNull ModalInteractionEvent e) {
        String modalId = e.getModalId();
        if (modalId == null || !modalId.startsWith(REJECT_MODAL_ID + ":")) {
            return;
        }

        String targetUserId = modalId.substring((REJECT_MODAL_ID + ":").length());
        if (targetUserId.isBlank() || e.getGuild() == null) {
            return;
        }

        String guildId = e.getGuild().getId();
        String reason = e.getValue("rejectReason") == null ? "" : e.getValue("rejectReason").getAsString();
        if (reason != null) {
            reason = reason.trim();
        }
        final String finalReason = reason;
        final var jda = e.getJDA();

        jda.retrieveUserById(targetUserId).queue(
                target -> {
                    if (target == null) {
                        e.reply(messages.get("discord.application.review.user_not_found")).setEphemeral(true).queue();
                        return;
                    }

                    updateApplicationStatus(guildId, targetUserId, "rejected");
                    deleteReviewMessage(guildId, targetUserId, jda);

                    if (finalReason == null || finalReason.isBlank()) {
                        target.openPrivateChannel()
                                .flatMap(channel -> channel.sendMessage(messages.get("discord.application.rejected_dm")))
                                .queue(null, ignored -> {});
                    } else {
                        target.openPrivateChannel()
                                .flatMap(channel -> channel.sendMessage(messages.get("discord.application.rejected_dm_reason", "reason", finalReason)))
                                .queue(null, ignored -> {});
                    }

                    logApplicationDecision(guildId, e.getUser(), targetUserId, false, finalReason, jda);
                    e.reply(messages.get("discord.application.review.rejected")).setEphemeral(true).queue();
                },
                failure -> e.reply(messages.get("discord.application.review.user_not_found")).setEphemeral(true).queue()
        );
    }

    private void acceptApplication(String guildId, String targetUserId, String minecraftName, User reviewer, User target, ButtonInteractionEvent e) {
        JsonObject app = getApplication(guildId, targetUserId);
        String name = minecraftName == null || minecraftName.isBlank() ? (app != null && app.has("minecraftName") ? app.get("minecraftName").getAsString() : target.getName()) : minecraftName.trim();
        if (name == null || name.isBlank()) {
            e.reply(messages.get("discord.application.review.user_not_found")).setEphemeral(true).queue();
            return;
        }

        UUIDUtil.getOnlineUuidAsync(name).whenComplete((uuid, throwable) -> {
            if (throwable != null || uuid == null) {
                e.reply(messages.get("discord.application.review.user_not_found")).setEphemeral(true).queue();
                logApplicationDecision(guildId, reviewer, targetUserId, false, messages.get("discord.application.review.accept_failed_reason"), e.getJDA());
                return;
            }

            Bukkit.getScheduler().runTask(MWLConnect.getPlugin(MWLConnect.class), () -> {
                WhitelistAPI whitelistApi = MWLConnect.getPlugin(MWLConnect.class).getWhitelistApi();
                boolean success = whitelistApi.addPlayer(uuid, name);
                if (success) {
                    accountHandler.matchAccount(name, targetUserId);
                    updateApplicationStatus(guildId, targetUserId, "accepted");
                    deleteReviewMessage(guildId, targetUserId, e.getJDA());
                    target.openPrivateChannel()
                            .flatMap(channel -> channel.sendMessage(messages.get("discord.application.accepted_dm")))
                            .queue(null, ignored -> {});
                    logApplicationDecision(guildId, reviewer, targetUserId, true, null, e.getJDA());
                    e.reply(messages.get("discord.application.review.accepted")).setEphemeral(true).queue();
                } else {
                    e.reply(messages.get("discord.application.review.accept_failed")).setEphemeral(true).queue();
                    logApplicationDecision(guildId, reviewer, targetUserId, false, messages.get("discord.application.review.accept_failed_reason"), e.getJDA());
                }
            });
        });
    }

    private Modal buildApplicationModal() {
        return Modal.create(MODAL_ID, messages.get("discord.application.modal.title"))
                .addComponents(
                        net.dv8tion.jda.api.components.label.Label.of(
                                messages.get("discord.application.modal.age_label"),
                                TextInput.create("age", TextInputStyle.SHORT)
                                        .setPlaceholder(messages.get("discord.application.modal.age_placeholder"))
                                        .setRequired(true)
                                        .setMinLength(1)
                                        .setMaxLength(3)
                                        .build()
                        ),
                        net.dv8tion.jda.api.components.label.Label.of(
                                messages.get("discord.application.modal.minecraft_name_label"),
                                TextInput.create("minecraftName", TextInputStyle.SHORT)
                                        .setPlaceholder(messages.get("discord.application.modal.minecraft_name_placeholder"))
                                        .setRequired(true)
                                        .setMinLength(2)
                                        .setMaxLength(32)
                                        .build()
                        ),
                        net.dv8tion.jda.api.components.label.Label.of(
                                messages.get("discord.application.modal.application_label"),
                                TextInput.create("applicationText", TextInputStyle.PARAGRAPH)
                                        .setPlaceholder(messages.get("discord.application.modal.application_placeholder"))
                                        .setRequired(true)
                                        .setMinLength(20)
                                        .setMaxLength(2000)
                                        .build()
                        )
                )
                .build();
    }

    private Modal buildRejectModal(String targetUserId) {
        return Modal.create(REJECT_MODAL_ID + ":" + targetUserId, messages.get("discord.application.reject_modal.title"))
                .addComponents(
                        net.dv8tion.jda.api.components.label.Label.of(
                                messages.get("discord.application.reject_modal.reason_label"),
                                TextInput.create("rejectReason", TextInputStyle.PARAGRAPH)
                                        .setPlaceholder(messages.get("discord.application.reject_modal.reason_placeholder"))
                                        .setRequired(false)
                                        .setMinLength(0)
                                        .setMaxLength(2000)
                                        .build()
                        )
                )
                .build();
    }

    private EmbedBuilder buildReviewEmbed(User applicant, String minecraftName, int age, String applicationText) {
        return new EmbedBuilder()
                .setTitle(messages.get("discord.application.review.title"))
                .setDescription(messages.get("discord.application.review.description", "user", applicant.getAsMention()))
                .setColor(new Color(60, 145, 255))
                .addField(messages.get("discord.application.review.age_field"), String.valueOf(age), true)
                .addField(messages.get("discord.application.review.minecraft_name_field"), minecraftName, true)
                .addField(messages.get("discord.application.review.application_field"), applicationText, false)
                .setThumbnail("https://mc-heads.net/avatar/" + minecraftName + "/128")
                .setTimestamp(Instant.now())
                .setFooter(messages.get("discord.application.review.footer"));
    }

    private void setReviewMessageId(String guildId, String userId, String messageId) {
        JsonObject root = readStorage();
        JsonArray guilds = root.getAsJsonArray("guilds");
        for (JsonElement element : guilds) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject guild = element.getAsJsonObject();
            if (guild.has("guildId") && guild.get("guildId").getAsString().equals(guildId)) {
                JsonArray apps = guild.getAsJsonArray("applications");
                for (JsonElement appElement : apps) {
                    if (!appElement.isJsonObject()) {
                        continue;
                    }
                    JsonObject app = appElement.getAsJsonObject();
                    if (app.has("userId") && app.get("userId").getAsString().equals(userId)) {
                        app.addProperty("reviewMessageId", messageId);
                        writeStorage(root);
                        return;
                    }
                }
            }
        }
    }

    private JsonObject getApplication(String guildId, String userId) {
        JsonObject guild = getGuildEntry(guildId);
        JsonArray list = guild.getAsJsonArray("applications");
        for (JsonElement element : list) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject app = element.getAsJsonObject();
            if (app.has("userId") && app.get("userId").getAsString().equals(userId)) {
                return app;
            }
        }
        return null;
    }

    private void deleteReviewMessage(String guildId, String userId, net.dv8tion.jda.api.JDA jda) {
        JsonObject app = getApplication(guildId, userId);
        if (app == null || !app.has("reviewMessageId")) {
            return;
        }

        String messageId = app.get("reviewMessageId").getAsString();
        String channelId = getChannelId(guildId, "ReviewChannel");
        if (messageId == null || messageId.isBlank() || channelId == null || channelId.isBlank() || jda == null) {
            return;
        }

        var guild = jda.getGuildById(guildId);
        if (guild == null) {
            return;
        }

        TextChannel reviewChannel = guild.getTextChannelById(channelId);
        if (reviewChannel == null) {
            return;
        }

        reviewChannel.retrieveMessageById(messageId)
                .queue(message -> message.delete().queue(null, ignored -> {}), ignored -> {});
    }

    private void logApplicationDecision(String guildId, User reviewer, String targetUserId, boolean accepted, String reason, net.dv8tion.jda.api.JDA jda) {
        String logChannelId = getChannelId(guildId, "LogChannel");
        if (logChannelId == null || logChannelId.isBlank() || jda == null) {
            return;
        }

        var guild = jda.getGuildById(guildId);
        if (guild == null) {
            return;
        }

        TextChannel channel = guild.getTextChannelById(logChannelId);
        if (channel == null) {
            return;
        }

        JsonObject app = getApplication(guildId, targetUserId);
        String applicantName = app != null && app.has("minecraftName")
                ? app.get("minecraftName").getAsString()
                : (accountHandler.getMinecraftUsername(targetUserId) != null
                ? accountHandler.getMinecraftUsername(targetUserId)
                : messages.get("discord.application.log.unknown"));
        String uuidText = (app != null && app.has("uuid")) ? app.get("uuid").getAsString() : null;

        String actionText = accepted ? messages.get("discord.application.log.action_accepted") : messages.get("discord.application.log.action_rejected");

        EmbedBuilder builder = new EmbedBuilder()
                .setTitle(accepted ? messages.get("discord.application.log.title_accepted") : messages.get("discord.application.log.title_rejected"))
                .setColor(accepted ? new Color(26, 235, 113) : new Color(235, 26, 61))
                .addField(messages.get("discord.application.log.action"), actionText, true)
                .addField(messages.get("discord.application.log.player"), applicantName + " (<@" + targetUserId + ">)", true)
                .addField(messages.get("discord.application.log.reviewed_by"), reviewer != null ? reviewer.getAsMention() : messages.get("discord.application.log.unknown"), true);

        if (uuidText != null && !uuidText.isBlank() && !uuidText.equalsIgnoreCase("unknown") && !uuidText.equals(messages.get("discord.application.log.no_uuid"))) {
            builder.addField(messages.get("discord.application.log.uuid"), "`" + uuidText + "`", true);
        }

        if (reason != null && !reason.isBlank()) {
            builder.addField(messages.get("discord.application.log.reason"), reason, false);
        }

        builder.setThumbnail("https://mc-heads.net/avatar/" + applicantName + "/128")
                .setFooter(messages.get("discord.application.review.footer"))
                .setTimestamp(Instant.now());

        channel.sendMessageEmbeds(builder.build()).queue();
    }

    private File getStorageFile() {
        File dir = MWLConnect.getPlugin(MWLConnect.class).getDataFolder();
        return new File(dir, "applications.json");
    }

    private JsonObject readStorage() {
        File file = getStorageFile();
        if (!file.exists()) {
            JsonObject empty = new JsonObject();
            empty.add("guilds", new JsonArray());
            writeStorage(empty);
            return empty;
        }

        try (FileReader reader = new FileReader(file)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (root == null || root.isJsonNull()) {
                JsonObject empty = new JsonObject();
                empty.add("guilds", new JsonArray());
                return empty;
            }
            if (root.isJsonObject()) {
                JsonObject json = root.getAsJsonObject();
                if (!json.has("guilds")) {
                    json.add("guilds", new JsonArray());
                }
                return json;
            }
        } catch (IOException e) {
            e.printStackTrace();
        }

        JsonObject empty = new JsonObject();
        empty.add("guilds", new JsonArray());
        return empty;
    }

    private void writeStorage(JsonObject root) {
        File file = getStorageFile();
        file.getParentFile().mkdirs();
        try (FileWriter writer = new FileWriter(file)) {
            gson.toJson(root, writer);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private JsonObject getGuildEntry(String guildId) {
        JsonObject root = readStorage();
        JsonArray guilds = root.getAsJsonArray("guilds");
        for (JsonElement element : guilds) {
            if (element.isJsonObject()) {
                JsonObject guild = element.getAsJsonObject();
                if (guild.has("guildId") && guild.get("guildId").getAsString().equals(guildId)) {
                    return guild;
                }
            }
        }

        JsonObject newGuild = new JsonObject();
        newGuild.addProperty("guildId", guildId);
        newGuild.add("applications", new JsonArray());
        guilds.add(newGuild);
        writeStorage(root);
        return newGuild;
    }

    private boolean hasApplied(String guildId, String userId) {
        JsonObject guild = getGuildEntry(guildId);
        JsonArray list = guild.getAsJsonArray("applications");
        for (JsonElement element : list) {
            if (element.isJsonObject()) {
                JsonObject app = element.getAsJsonObject();
                if (app.has("userId") && app.get("userId").getAsString().equals(userId)) {
                    return true;
                }
            }
        }
        return false;
    }

    private void saveApplication(String guildId, String userId, String minecraftName, int age, String applicationText, String status) {
        JsonObject root = readStorage();
        JsonArray guilds = root.getAsJsonArray("guilds");
        JsonObject guild = null;
        for (JsonElement element : guilds) {
            if (element.isJsonObject()) {
                JsonObject obj = element.getAsJsonObject();
                if (obj.has("guildId") && obj.get("guildId").getAsString().equals(guildId)) {
                    guild = obj;
                    break;
                }
            }
        }

        if (guild == null) {
            guild = new JsonObject();
            guild.addProperty("guildId", guildId);
            guild.add("applications", new JsonArray());
            guilds.add(guild);
        }

        JsonArray applications = guild.getAsJsonArray("applications");
        JsonObject existing = null;
        for (JsonElement element : applications) {
            if (element.isJsonObject()) {
                JsonObject app = element.getAsJsonObject();
                if (app.has("userId") && app.get("userId").getAsString().equals(userId)) {
                    existing = app;
                    break;
                }
            }
        }

        JsonObject app = existing != null ? existing : new JsonObject();
        app.addProperty("userId", userId);
        app.addProperty("minecraftName", minecraftName);
        app.addProperty("age", age);
        app.addProperty("applicationText", applicationText);
        app.addProperty("status", status);
        app.addProperty("createdAt", System.currentTimeMillis());

        if (existing == null) {
            applications.add(app);
        }

        writeStorage(root);
    }

    private void updateApplicationStatus(String guildId, String userId, String status) {
        JsonObject root = readStorage();
        JsonArray guilds = root.getAsJsonArray("guilds");
        for (JsonElement element : guilds) {
            if (element.isJsonObject()) {
                JsonObject guild = element.getAsJsonObject();
                if (guild.has("guildId") && guild.get("guildId").getAsString().equals(guildId)) {
                    JsonArray applications = guild.getAsJsonArray("applications");
                    for (JsonElement appElement : applications) {
                        if (appElement.isJsonObject()) {
                            JsonObject app = appElement.getAsJsonObject();
                            if (app.has("userId") && app.get("userId").getAsString().equals(userId)) {
                                app.addProperty("status", status);
                                writeStorage(root);
                                return;
                            }
                        }
                    }
                }
            }
        }
    }

    private void removeApplicationRecord(String guildId, String userId) {
        JsonObject root = readStorage();
        JsonArray guilds = root.getAsJsonArray("guilds");
        for (JsonElement element : guilds) {
            if (element.isJsonObject()) {
                JsonObject guild = element.getAsJsonObject();
                if (guild.has("guildId") && guild.get("guildId").getAsString().equals(guildId)) {
                    JsonArray applications = guild.getAsJsonArray("applications");
                    JsonArray updated = new JsonArray();
                    for (JsonElement appElement : applications) {
                        if (appElement.isJsonObject()) {
                            JsonObject app = appElement.getAsJsonObject();
                            if (!(app.has("userId") && app.get("userId").getAsString().equals(userId))) {
                                updated.add(app);
                            }
                        }
                    }
                    guild.add("applications", updated);
                    writeStorage(root);
                    return;
                }
            }
        }
    }

    private String getChannelId(String guildId, String channelType) {
        if (guildId == null || guildId.isBlank()) {
            return null;
        }
        File file = new File(MWLConnect.getPlugin(MWLConnect.class).getDataFolder(), "channels.json");
        if (!file.exists()) {
            return null;
        }

        try (FileReader reader = new FileReader(file)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (root.isJsonArray()) {
                for (JsonElement element : root.getAsJsonArray()) {
                    if (!element.isJsonObject()) {
                        continue;
                    }
                    JsonObject guild = element.getAsJsonObject();
                    if (guild.has("guildID") && guild.get("guildID").getAsString().equals(guildId) && guild.has(channelType)) {
                        String value = guild.get(channelType).getAsString();
                        if (value != null && !value.isBlank()) {
                            return value;
                        }
                    }
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        return null;
    }
}
