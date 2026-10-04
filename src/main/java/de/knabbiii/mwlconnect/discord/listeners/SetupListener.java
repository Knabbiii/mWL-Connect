package de.knabbiii.mwlconnect.discord.listeners;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.section.Section;
import net.dv8tion.jda.api.components.selections.EntitySelectMenu;
import net.dv8tion.jda.api.components.selections.SelectOption;
import net.dv8tion.jda.api.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.components.separator.Separator;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.EntitySelectInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.jspecify.annotations.NonNull;

import java.io.File;
import java.io.FileWriter;
import java.io.FileReader;
import java.io.IOException;
import java.util.Objects;

public class SetupListener extends ListenerAdapter {
    private final Messages messages;

    public SetupListener(Messages messages) {
        this.messages = messages;
    }

    private Container buildSetupContainer() {
        return buildSetupContainer(null);
    }

    private Container buildSetupContainer(String guildID) {
        boolean applicationEnabled = MWLConnect.getPlugin(MWLConnect.class).getDiscordConfig().getBoolean("application.enabled", false);
        boolean logSet = isChannelSet(guildID, "LogChannel");
        boolean appSet = isChannelSet(guildID, "ApplicationChannel");
        boolean reviewSet = isChannelSet(guildID, "ReviewChannel");
        boolean tempbanRoleSet = isChannelSet(guildID, "TempbanRole");

        Button logButton = logSet
                ? Button.success("setupLogChannel", "Log Channel")
                : Button.primary("setupLogChannel", "Log Channel");

        Button tempbanRoleButton = tempbanRoleSet
                ? Button.success("setupTempbanRole", "Tempban Role")
                : Button.primary("setupTempbanRole", "Tempban Role");

        Button appButton = appSet
                ? Button.success("setupBewerbungsChannel", "Application Channel")
                : Button.primary("setupBewerbungsChannel", "Application Channel");

        Button reviewButton = reviewSet
                ? Button.success("setupReviewChannel", "Review Channel")
                : Button.primary("setupReviewChannel", "Review Channel");

        StringSelectMenu.Builder languageMenuBuilder = StringSelectMenu.create("setupLanguage")
                .setPlaceholder(messages.get("discord.setupMenu.language_select"));
        for (String language : messages.getAvailableLanguages()) {
            String label = switch (language.toLowerCase(java.util.Locale.ROOT)) {
                case "de" -> "Deutsch";
                case "en" -> "English";
                default -> language.toUpperCase(java.util.Locale.ROOT);
            };
            SelectOption option = SelectOption.of(label, language)
                    .withDefault(language.equalsIgnoreCase(messages.getCurrentLanguage()));
            languageMenuBuilder.addOptions(option);
        }
        StringSelectMenu languageMenu = languageMenuBuilder.build();

        if (applicationEnabled) {
            return Container.of(
                    TextDisplay.of("**Setup-Menu**"),
                    Separator.createDivider(Separator.Spacing.SMALL),
                    Section.of(logButton, TextDisplay.of("**Log-Channel**")),
                    Separator.createDivider(Separator.Spacing.SMALL),
                    Section.of(tempbanRoleButton, TextDisplay.of("**Tempban-Rolle**")),
                    Separator.createDivider(Separator.Spacing.SMALL),
                    Section.of(appButton, TextDisplay.of("**Bewerbungs-Channel**")),
                    Separator.createDivider(Separator.Spacing.SMALL),
                    Section.of(reviewButton, TextDisplay.of("**Review-Channel**")),
                    ActionRow.of(languageMenu),
                    ActionRow.of(Button.danger("closeSetup", "Close"))
            );
        }

        return Container.of(
                TextDisplay.of("**Setup-Menu**"),
                Separator.createDivider(Separator.Spacing.SMALL),
                Section.of(logButton, TextDisplay.of("**Log-Channel**")),
                Separator.createDivider(Separator.Spacing.SMALL),
                Section.of(tempbanRoleButton, TextDisplay.of("**Tempban-Rolle**")),
                ActionRow.of(languageMenu),
                ActionRow.of(Button.danger("closeSetup", "Close"))
        );
    }

    public boolean isChannelSet(String guildID, String channelType) {
        return getChannelId(guildID, channelType) != null;
    }

    public String getChannelId(String guildID, String channelType) {
        JsonObject guildEntry = getGuildChannelConfig(guildID);
        if (guildEntry == null || !guildEntry.has(channelType)) {
            return null;
        }
        JsonElement element = guildEntry.get(channelType);
        if (element.isJsonNull()) {
            return null;
        }
        String channelId = element.getAsString().trim();
        return channelId.isEmpty() ? null : channelId;
    }

    private JsonObject getGuildChannelConfig(String guildID) {
        if (guildID == null || guildID.isBlank()) {
            return null;
        }
        checkForJSON();
        File file = getJSONFile();
        try (FileReader reader = new FileReader(file)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (parsed.isJsonArray()) {
                for (JsonElement element : parsed.getAsJsonArray()) {
                    if (element.isJsonObject()) {
                        JsonObject obj = element.getAsJsonObject();
                        if (obj.has("guildID") && obj.get("guildID").getAsString().equals(guildID)) {
                            return obj;
                        }
                    }
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        return null;
    }

    @Override
    public void onSlashCommandInteraction(@NonNull SlashCommandInteractionEvent e) {
        if (e.getName().equals("setup")) {
            String guildID = e.getGuild() != null ? e.getGuild().getId() : null;
            e.replyComponents(buildSetupContainer(guildID))
                    .setEphemeral(true)
                    .useComponentsV2(true)
                    .queue();
        }
    }


    @Override
    public void onButtonInteraction(@NonNull ButtonInteractionEvent e) {
        String componentID = e.getComponentId();
        String guildID = e.getGuild() != null ? e.getGuild().getId() : null;
        //LogChannel Setup Handler
        switch (componentID) {
            case "setupLogChannel" -> {
                EntitySelectMenu.Builder menuBuilder = EntitySelectMenu.create("chooseLogChannel", EntitySelectMenu.SelectTarget.CHANNEL);
                String currentChannelId = getChannelId(guildID, "LogChannel");
                if (currentChannelId != null) {
                    menuBuilder.setDefaultValues(EntitySelectMenu.DefaultValue.channel(currentChannelId));
                }

                Container logChannelContainer = Container.of(
                        TextDisplay.of(messages.get("discord.setupMenu.logChannelMsg")),
                        ActionRow.of(menuBuilder.build()),
                        ActionRow.of(Button.primary("returnSetup", "<<"))
                );

                e.editComponents(logChannelContainer)
                        .useComponentsV2(true)
                        .queue();
            }

            case "setupTempbanRole" -> {
                EntitySelectMenu.Builder menuBuilder = EntitySelectMenu.create("chooseTempbanRole", EntitySelectMenu.SelectTarget.ROLE);
                String currentRoleId = getChannelId(guildID, "TempbanRole");
                if (currentRoleId != null) {
                    menuBuilder.setDefaultValues(EntitySelectMenu.DefaultValue.role(currentRoleId));
                }

                Container tempbanRoleContainer = Container.of(
                        TextDisplay.of(messages.get("discord.setupMenu.tempbanRoleMsg")),
                        ActionRow.of(menuBuilder.build()),
                        ActionRow.of(Button.primary("returnSetup", "<<"))
                );

                e.editComponents(tempbanRoleContainer)
                        .useComponentsV2(true)
                        .queue();
            }

            case "setupBewerbungsChannel" -> {
                if (!MWLConnect.getPlugin(MWLConnect.class).getDiscordConfig().getBoolean("application.enabled", false)) {
                    e.reply(messages.get("discord.application.disabled")).setEphemeral(true).queue();
                    return;
                }

                EntitySelectMenu.Builder menuBuilder = EntitySelectMenu.create("chooseApplicationChannel", EntitySelectMenu.SelectTarget.CHANNEL);
                String currentChannelId = getChannelId(guildID, "ApplicationChannel");
                if (currentChannelId != null) {
                    menuBuilder.setDefaultValues(EntitySelectMenu.DefaultValue.channel(currentChannelId));
                }

                Container applicationChannelContainer = Container.of(
                        TextDisplay.of(messages.get("discord.setupMenu.applicationChannelMsg")),
                        ActionRow.of(menuBuilder.build()),
                        ActionRow.of(Button.primary("returnSetup", "<<"))
                );

                e.editComponents(applicationChannelContainer)
                        .useComponentsV2(true)
                        .queue();
            }

            case "setupReviewChannel" -> {
                if (!MWLConnect.getPlugin(MWLConnect.class).getDiscordConfig().getBoolean("application.enabled", false)) {
                    e.reply(messages.get("discord.application.disabled")).setEphemeral(true).queue();
                    return;
                }

                EntitySelectMenu.Builder menuBuilder = EntitySelectMenu.create("chooseReviewChannel", EntitySelectMenu.SelectTarget.CHANNEL);
                String currentChannelId = getChannelId(guildID, "ReviewChannel");
                if (currentChannelId != null) {
                    menuBuilder.setDefaultValues(EntitySelectMenu.DefaultValue.channel(currentChannelId));
                }

                Container reviewChannelContainer = Container.of(
                        TextDisplay.of(messages.get("discord.setupMenu.reviewChannelMsg")),
                        ActionRow.of(menuBuilder.build()),
                        ActionRow.of(Button.primary("returnSetup", "<<"))
                );

                e.editComponents(reviewChannelContainer)
                        .useComponentsV2(true)
                        .queue();
            }

            case "closeSetup" -> {
                e.deferEdit().queue();
                e.getMessage().delete().queue();
            }

            case "returnSetup" -> {
                e.editComponents(buildSetupContainer(e.getGuild().getId()))
                        .useComponentsV2(true)
                        .queue();
            }
        }
    }

    @Override
    public void onStringSelectInteraction(@NonNull StringSelectInteractionEvent e) {
        if ("setupLanguage".equals(e.getComponentId())) {
            String selected = e.getValues().isEmpty() ? "en" : e.getValues().get(0);
            var config = MWLConnect.getPlugin(MWLConnect.class).getDiscordConfig();
            config.set("language", selected);
            MWLConnect.getPlugin(MWLConnect.class).saveDiscordConfig();
            messages.reload();
            e.editComponents(buildSetupContainer(e.getGuild() != null ? e.getGuild().getId() : null))
                    .useComponentsV2(true)
                    .queue();
            return;
        }
    }

    @Override
    public void onEntitySelectInteraction(@NonNull EntitySelectInteractionEvent e) {
        if (!MWLConnect.getPlugin(MWLConnect.class).getDiscordConfig().getBoolean("application.enabled", false)
                && ("chooseApplicationChannel".equals(e.getComponentId()) || "chooseReviewChannel".equals(e.getComponentId()))) {
            e.reply(messages.get("discord.application.disabled")).setEphemeral(true).queue();
            return;
        }

        switch (e.getComponentId()) {
            case "chooseLogChannel" -> handleChannelSelection(e, "LogChannel");
            case "chooseTempbanRole" -> handleChannelSelection(e, "TempbanRole");
            case "chooseApplicationChannel" -> handleChannelSelection(e, "ApplicationChannel");
            case "chooseReviewChannel" -> handleChannelSelection(e, "ReviewChannel");
        }
    }

    private void handleChannelSelection(@NonNull EntitySelectInteractionEvent e, String channelType) {
        if ("ApplicationChannel".equals(channelType) || "ReviewChannel".equals(channelType)) {
            if (!MWLConnect.getPlugin(MWLConnect.class).getDiscordConfig().getBoolean("application.enabled", false)) {
                e.reply(messages.get("discord.application.disabled")).setEphemeral(true).queue();
                return;
            }
        }

        String channelID = e.getValues().get(0).getId();
        String guildID = Objects.requireNonNull(e.getGuild()).getId();
        insertChannelInfo(channelID, guildID, channelType);

        if ("ApplicationChannel".equals(channelType) && MWLConnect.getPlugin(MWLConnect.class).getDiscordConfig().getBoolean("application.enabled", false)) {
            sendApplicationPrompt(e.getJDA(), guildID, channelID);
        }

        e.editComponents(buildSetupContainer(guildID))
                .useComponentsV2(true)
                .queue();
    }

    private void sendApplicationPrompt(net.dv8tion.jda.api.JDA jda, String guildID, String channelID) {
        if (guildID == null || channelID == null || jda == null) {
            return;
        }

        var guild = jda.getGuildById(guildID);
        if (guild == null) {
            return;
        }

        var channel = guild.getTextChannelById(channelID);
        if (channel == null) {
            return;
        }

        channel.sendMessageEmbeds(new EmbedBuilder()
                        .setTitle(messages.get("discord.application.embed.title"))
                        .setDescription(messages.get("discord.application.embed.description"))
                        .setColor(new java.awt.Color(58, 162, 255))
                        .setTimestamp(java.time.Instant.now())
                        .build())
                .setComponents(ActionRow.of(Button.primary("application-open-modal", messages.get("discord.application.embed.button_text"))))
                .queue();
    }

    private void insertChannelInfo(String channelID, String guildID, String channelType) {
        checkForJSON();

        File file = getJSONFile();
        JsonArray guilds;

        try (FileReader reader = new FileReader(file)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            guilds = parsed.isJsonArray() ? parsed.getAsJsonArray() : new JsonArray();
        } catch (IOException e) {
            guilds = new JsonArray();
        }

        JsonObject guildEntry = null;
        for (JsonElement element : guilds) {
            JsonObject obj = element.getAsJsonObject();
            if (obj.has("guildID") && obj.get("guildID").getAsString().equals(guildID)) {
                guildEntry = obj;
                break;
            }
        }

        if (guildEntry == null) {
            guildEntry = new JsonObject();
            guildEntry.addProperty("guildID", guildID);
            guilds.add(guildEntry);
        }

        guildEntry.addProperty(channelType, channelID);

        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        try (FileWriter writer = new FileWriter(file)) {
            gson.toJson(guilds, writer);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private boolean checkForJSON() {
        File file = getJSONFile();
        if (!file.exists()) {
            generateJSON();
        }
        return file.exists();
    }

    public void generateJSON() {
        if (getJSONFile().exists()) return;
        Gson gson = new GsonBuilder().setPrettyPrinting().create();

        File file = getJSONFile();
        file.getParentFile().mkdirs();
        try (FileWriter writer = new FileWriter(file)) {
            gson.toJson(new JsonArray(), writer);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }



    private File getJSONFile() {
        return new File(MWLConnect.getPlugin(MWLConnect.class).getDataFolder(), "channels.json");
    }
}
