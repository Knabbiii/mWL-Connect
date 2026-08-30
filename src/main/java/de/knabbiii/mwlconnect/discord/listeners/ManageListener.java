package de.knabbiii.mwlconnect.discord.listeners;

import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import me.truec0der.mwhitelist.util.UUIDUtil;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.section.Section;
import net.dv8tion.jda.api.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.components.separator.Separator;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.components.textinput.TextInput;
import net.dv8tion.jda.api.components.textinput.TextInputStyle;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.modals.Modal;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import org.bukkit.configuration.file.FileConfiguration;
import org.jspecify.annotations.NonNull;

import java.awt.Color;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class ManageListener extends ListenerAdapter {
    private final Messages messages;
    private final WhitelistAPI whitelistApi;

    public ManageListener(Messages messages, WhitelistAPI whitelistApi) {
        this.messages = messages;
        this.whitelistApi = whitelistApi;
    }

    @Override
    public void onSlashCommandInteraction(@NonNull SlashCommandInteractionEvent e) {
        if (!"manage".equals(e.getName())) {
            return;
        }

        if (e.getGuild() == null) {
            e.reply(messages.get("discord.application.guild_only")).setEphemeral(true).queue();
            return;
        }

        e.replyComponents(buildManageContainer())
                .setEphemeral(true)
                .useComponentsV2(true)
                .queue();
    }

    @Override
    public void onButtonInteraction(@NonNull ButtonInteractionEvent e) {
        String componentId = e.getComponentId();
        if (componentId == null) {
            return;
        }

        switch (componentId) {
            case "manage-toggle-app" -> toggleApplication(e);
            case "manage-toggle-whitelist" -> toggleWhitelist(e);
            case "manage-add-player" -> e.replyModal(buildPlayerModal("manage-modal:add", "Add player")).queue();
            case "manage-addtemp-player" -> e.replyModal(buildTempModal("manage-modal:addtemp", "Add temporary whitelist")).queue();
            case "manage-remove-player" -> e.editComponents(buildSelectionContainer("remove")).useComponentsV2(true).queue();
            case "manage-settemp-player" -> e.editComponents(buildSelectionContainer("settemp")).useComponentsV2(true).queue();
            case "manage-extendtemp-player" -> e.editComponents(buildSelectionContainer("extendtemp")).useComponentsV2(true).queue();
            case "manage-back" -> e.editComponents(buildManageContainer()).useComponentsV2(true).queue();
            case "manage-close" -> {
                e.deferEdit().queue();
                if (e.getMessage() != null) {
                    e.getMessage().delete().queue(null, ignored -> {});
                }
            }
            default -> {
                if (componentId.startsWith("manage-select:")) {
                    // handled by StringSelectInteraction
                }
            }
        }
    }

    @Override
    public void onStringSelectInteraction(@NonNull StringSelectInteractionEvent e) {
        String componentId = e.getComponentId();
        if (componentId == null || !componentId.startsWith("manage-select:")) {
            return;
        }

        String action = componentId.substring("manage-select:".length());
        String selected = e.getValues().isEmpty() ? null : e.getValues().get(0);
        if (selected == null || "none".equals(selected)) {
            return;
        }

        switch (action) {
            case "remove" -> removePlayer(e, selected);
            case "settemp" -> e.replyModal(buildTempModal("manage-modal:settemp", "Set temporary whitelist", selected)).queue();
            case "extendtemp" -> e.replyModal(buildTempModal("manage-modal:extendtemp", "Extend temporary whitelist", selected)).queue();
            default -> {}
        }
    }

    @Override
    public void onModalInteraction(@NonNull ModalInteractionEvent e) {
        String modalId = e.getModalId();
        if (modalId == null || !modalId.startsWith("manage-modal:")) {
            return;
        }

        String action = modalId.substring("manage-modal:".length());
        String name = e.getValue("playerName") == null ? "" : e.getValue("playerName").getAsString();
        name = name == null ? "" : name.trim();
        if (name.isBlank()) {
            e.reply(messages.get("discord.manage.invalid_player")).setEphemeral(true).queue();
            return;
        }

        switch (action) {
            case "add" -> handleAddPlayer(e, name);
            case "addtemp" -> handleTempAction(e, name, "addtemp");
            case "settemp" -> handleTempAction(e, name, "settemp");
            case "extendtemp" -> handleTempAction(e, name, "extendtemp");
            default -> {}
        }
    }

    private Container buildManageContainer() {
        FileConfiguration config = MWLConnect.getPlugin(MWLConnect.class).getConfig();
        boolean applicationEnabled = config.getBoolean("application.enabled", false);
        boolean whitelistEnabled = whitelistApi.isWhitelistEnabled();

        return Container.of(
                TextDisplay.of("**" + messages.get("discord.manage.title") + "**"),
                Separator.createDivider(Separator.Spacing.SMALL),
                Section.of(
                        Button.primary("manage-toggle-app", applicationEnabled ? messages.get("discord.manage.disable_application") : messages.get("discord.manage.enable_application")),
                        TextDisplay.of("**" + messages.get("discord.manage.feature_application") + "**: " + statusLabel(applicationEnabled))
                ),
                Section.of(
                        Button.primary("manage-toggle-whitelist", whitelistEnabled ? messages.get("discord.manage.disable_whitelist") : messages.get("discord.manage.enable_whitelist")),
                        TextDisplay.of("**" + messages.get("discord.manage.feature_whitelist") + "**: " + statusLabel(whitelistEnabled))
                ),
                Separator.createDivider(Separator.Spacing.SMALL),
                TextDisplay.of("**" + messages.get("discord.manage.player_count") + "**: " + getWhitelistedNames().size()),
                net.dv8tion.jda.api.components.actionrow.ActionRow.of(
                        Button.primary("manage-add-player", messages.get("discord.manage.add_player")),
                        Button.primary("manage-remove-player", messages.get("discord.manage.remove_player")),
                        Button.primary("manage-addtemp-player", messages.get("discord.manage.temp_add"))
                ),
                net.dv8tion.jda.api.components.actionrow.ActionRow.of(
                        Button.primary("manage-settemp-player", messages.get("discord.manage.temp_set")),
                        Button.primary("manage-extendtemp-player", messages.get("discord.manage.temp_extend")),
                        Button.danger("manage-close", messages.get("discord.manage.close"))
                )
        );
    }

    private Container buildSelectionContainer(String action) {
        StringSelectMenu.Builder builder = StringSelectMenu.create("manage-select:" + action)
                .setPlaceholder(messages.get("discord.manage.select_player"));

        List<String> names = getWhitelistedNames();
        if (names.isEmpty()) {
            builder.addOption(messages.get("discord.manage.no_players"), "none", messages.get("discord.manage.no_players"));
        } else {
            for (String name : names) {
                builder.addOption(name, name, name);
            }
        }

        return Container.of(
                TextDisplay.of("**" + messages.get("discord.manage.select_player") + "**"),
                net.dv8tion.jda.api.components.actionrow.ActionRow.of(builder.build()),
                net.dv8tion.jda.api.components.actionrow.ActionRow.of(Button.secondary("manage-back", messages.get("discord.manage.back")))
        );
    }

    private Modal buildPlayerModal(String modalId, String title) {
        return Modal.create(modalId, title)
                .addComponents(
                        Label.of(
                                messages.get("discord.manage.player_name"),
                                TextInput.create("playerName", TextInputStyle.SHORT)
                                        .setRequired(true)
                                        .setMinLength(1)
                                        .setMaxLength(32)
                                        .build()
                        )
                )
                .build();
    }

    private Modal buildTempModal(String modalId, String title) {
        return buildTempModal(modalId, title, null);
    }

    private Modal buildTempModal(String modalId, String title, String selectedName) {
        TextInput.Builder nameBuilder = TextInput.create("playerName", TextInputStyle.SHORT)
                .setRequired(true)
                .setMinLength(1)
                .setMaxLength(32);
        if (selectedName != null && !selectedName.isBlank()) {
            nameBuilder.setValue(selectedName);
        }

        return Modal.create(modalId, title)
                .addComponents(
                        Label.of(messages.get("discord.manage.player_name"), nameBuilder.build()),
                        Label.of(messages.get("discord.manage.duration_minutes"),
                                TextInput.create("durationMinutes", TextInputStyle.SHORT)
                                        .setPlaceholder(messages.get("discord.manage.duration_placeholder"))
                                        .setRequired(true)
                                        .setMinLength(1)
                                        .setMaxLength(10)
                                        .build())
                )
                .build();
    }

    private void toggleApplication(ButtonInteractionEvent e) {
        FileConfiguration config = MWLConnect.getPlugin(MWLConnect.class).getConfig();
        boolean enabled = !config.getBoolean("application.enabled", false);
        config.set("application.enabled", enabled);
        MWLConnect.getPlugin(MWLConnect.class).saveConfig();
        logManageAction(e, "application", null, null, true, statusLabel(enabled));
        e.editComponents(buildManageContainer()).useComponentsV2(true).queue();
    }

    private void toggleWhitelist(ButtonInteractionEvent e) {
        boolean enabled = !whitelistApi.isWhitelistEnabled();
        boolean success = whitelistApi.setWhitelistEnabled(enabled);
        logManageAction(e, "whitelist", null, null, success, statusLabel(enabled));
        e.editComponents(buildManageContainer()).useComponentsV2(true).queue();
    }

    private void handleAddPlayer(ModalInteractionEvent e, String name) {
        whitelistApi.addPlayer(name).whenComplete((success, error) -> {
            if (error != null || !Boolean.TRUE.equals(success)) {
                logManageAction(e, "add", name, null, false, error == null ? "Whitelist update failed" : error.getMessage());
                e.reply(messages.get("discord.manage.add_failed", "name", name)).setEphemeral(true).queue();
                return;
            }
            resolveNameToUuid(name, uuid -> logManageAction(e, "add", name, uuid, true, "Permanent"));
            e.reply(messages.get("discord.manage.add_success", "name", name)).setEphemeral(true).queue();
        });
    }

    private void handleTempAction(ModalInteractionEvent e, String name, String action) {
        String durationText = e.getValue("durationMinutes") == null ? "" : e.getValue("durationMinutes").getAsString();
        double minutes;
        try {
            minutes = Double.parseDouble(durationText.trim());
        } catch (NumberFormatException ex) {
            e.reply(messages.get("discord.manage.invalid_duration")).setEphemeral(true).queue();
            return;
        }

        if (minutes <= 0) {
            e.reply(messages.get("discord.manage.invalid_duration")).setEphemeral(true).queue();
            return;
        }

        long durationMs = (long) (minutes * 60_000L);
        UUIDUtil.getOnlineUuidAsync(name).whenComplete((uuid, error) -> {
            if (error != null || uuid == null) {
                logManageAction(e, action, name, null, false, error == null ? "Player could not be resolved" : error.getMessage());
                e.reply(messages.get("discord.manage.player_not_found", "name", name)).setEphemeral(true).queue();
                return;
            }

            boolean success;
            switch (action) {
                case "addtemp" -> success = whitelistApi.addPlayerTemp(uuid, name, durationMs);
                case "settemp" -> success = whitelistApi.setPlayerTemp(uuid, durationMs);
                case "extendtemp" -> success = whitelistApi.extendPlayerTemp(uuid, durationMs);
                default -> success = false;
            }

            if (success) {
                logManageAction(e, action, name, uuid, true, minutes + " minute(s)");
                String template = switch (action) {
                    case "addtemp" -> "discord.manage.addtemp_success";
                    case "settemp" -> "discord.manage.settemp_success";
                    case "extendtemp" -> "discord.manage.extendtemp_success";
                    default -> "discord.manage.generic_success";
                };
                e.reply(messages.get(template, "name", name, "duration", String.valueOf((int) minutes))).setEphemeral(true).queue();
            } else {
                logManageAction(e, action, name, uuid, false, minutes + " minute(s)");
                String template = switch (action) {
                    case "addtemp" -> "discord.manage.addtemp_failed";
                    case "settemp" -> "discord.manage.settemp_failed";
                    case "extendtemp" -> "discord.manage.extendtemp_failed";
                    default -> "discord.manage.generic_failed";
                };
                e.reply(messages.get(template, "name", name, "duration", String.valueOf((int) minutes))).setEphemeral(true).queue();
            }
        });
    }

    private void removePlayer(StringSelectInteractionEvent e, String name) {
        whitelistApi.removePlayer(name).whenComplete((success, error) -> {
            if (error != null || !Boolean.TRUE.equals(success)) {
                logManageAction(e, "remove", name, null, false, error == null ? "Whitelist update failed" : error.getMessage());
                e.reply(messages.get("discord.manage.remove_failed", "name", name)).setEphemeral(true).queue();
                return;
            }
            resolveNameToUuid(name, uuid -> logManageAction(e, "remove", name, uuid, true, "Manage panel"));
            e.reply(messages.get("discord.manage.remove_success", "name", name)).setEphemeral(true).queue();
        });
    }

    private void logManageAction(Object interaction, String action, String name, UUID uuid, boolean success, String details) {
        net.dv8tion.jda.api.entities.Guild guild;
        net.dv8tion.jda.api.JDA jda;
        net.dv8tion.jda.api.entities.User user;
        if (interaction instanceof ButtonInteractionEvent button) {
            guild = button.getGuild();
            jda = button.getJDA();
            user = button.getUser();
        } else if (interaction instanceof ModalInteractionEvent modal) {
            guild = modal.getGuild();
            jda = modal.getJDA();
            user = modal.getUser();
        } else if (interaction instanceof StringSelectInteractionEvent select) {
            guild = select.getGuild();
            jda = select.getJDA();
            user = select.getUser();
        } else {
            return;
        }

        if (guild == null || jda == null) {
            return;
        }

        String channelId = new SetupListener(messages).getChannelId(guild.getId(), "LogChannel");
        if (channelId == null || channelId.isBlank()) {
            return;
        }
        TextChannel channel = guild.getTextChannelById(channelId);
        if (channel == null) {
            return;
        }

        String actionText = switch (action) {
            case "add" -> messages.get("discord.whitelist.log.add");
            case "remove" -> messages.get("discord.whitelist.log.remove");
            case "addtemp" -> messages.get("discord.whitelist.log.addtemp");
            case "settemp" -> messages.get("discord.whitelist.log.settemp");
            case "extendtemp" -> messages.get("discord.whitelist.log.extendtemp");
            default -> action;
        };
        String playerText = name == null || name.isBlank()
                ? messages.get("discord.whitelist.log.no_details")
                : name;
        String resultText = success
                ? messages.get("discord.whitelist.log.success")
                : messages.get("discord.whitelist.log.failed");

        EmbedBuilder embed = new EmbedBuilder()
                .setTitle(success
                        ? messages.get("discord.whitelist.log.title_success")
                        : messages.get("discord.whitelist.log.title_failed"))
                .setDescription("**" + messages.get("discord.whitelist.log.action") + ":** " + actionText)
                .setColor(success ? Color.GREEN : Color.RED)
                .addField(messages.get("discord.whitelist.log.actor"), user.getAsMention(), false)
                .addField(messages.get("discord.whitelist.log.player"), playerText, false)
                .addField(messages.get("discord.whitelist.log.uuid"),
                        uuid == null ? messages.get("discord.whitelist.log.no_uuid") : uuid.toString(), false)
                .addField(messages.get("discord.whitelist.log.result"), resultText, false)
                .addField(messages.get("discord.whitelist.log.details"),
                        details == null || details.isBlank()
                                ? messages.get("discord.whitelist.log.no_details")
                                : details, false)
                .setFooter(messages.get("discord.whitelist.log.footer"))
                .setTimestamp(Instant.now());

        channel.sendMessageEmbeds(embed.build()).queue(null, ignored -> {});
    }

    private void resolveNameToUuid(String name, java.util.function.Consumer<UUID> callback) {
        UUIDUtil.getOnlineUuidAsync(name).whenComplete((uuid, error) -> callback.accept(error == null ? uuid : null));
    }

    private List<String> getWhitelistedNames() {
        List<String> names = new ArrayList<>();
        for (Object entry : whitelistApi.getAll()) {
            String name = resolveEntryName(entry);
            if (name != null && !name.isBlank()) {
                names.add(name);
            }
        }
        return names;
    }

    private String resolveEntryName(Object entry) {
        if (entry == null) {
            return null;
        }

        for (String methodName : List.of("getName", "name")) {
            try {
                Method method = entry.getClass().getMethod(methodName);
                Object value = method.invoke(entry);
                if (value != null) {
                    return value.toString();
                }
            } catch (ReflectiveOperationException ignored) {
            }
        }

        try {
            Field field = entry.getClass().getDeclaredField("name");
            field.setAccessible(true);
            Object value = field.get(entry);
            if (value != null) {
                return value.toString();
            }
        } catch (ReflectiveOperationException ignored) {
        }

        return null;
    }

    private String statusLabel(boolean enabled) {
        return enabled ? messages.get("discord.manage.enabled") : messages.get("discord.manage.disabled");
    }
}
