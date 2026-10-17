package de.knabbiii.mwlconnect.discord.listeners;

import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import de.knabbiii.mwlconnect.utils.AccountHandler;
import de.knabbiii.mwlconnect.utils.AvatarUtil;
import de.knabbiii.mwlconnect.utils.DurationParser;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import me.truec0der.mwhitelist.util.UUIDUtil;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.textinput.TextInput;
import net.dv8tion.jda.api.components.textinput.TextInputStyle;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.UserContextInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.InteractionHook;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.modals.Modal;
import org.bukkit.Bukkit;
import org.jspecify.annotations.NonNull;

import java.awt.Color;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class WhitelistListener extends ListenerAdapter {
    private final Messages messages;
    private final WhitelistAPI whitelistApi;
    private final AccountHandler accountHandler;

    public WhitelistListener(Messages messages, WhitelistAPI whitelistApi, AccountHandler accountHandler) {
        this.messages = messages;
        this.whitelistApi = whitelistApi;
        this.accountHandler = accountHandler;
    }

    @Override
    public void onSlashCommandInteraction(@NonNull SlashCommandInteractionEvent e) {
        if (!"whitelist".equals(e.getName())) {
            return;
        }

        if (!"user".equals(e.getSubcommandGroup())) {
            return;
        }

        e.deferReply(true).queue();

        switch (Objects.requireNonNull(e.getSubcommandName())) {
            case "add" -> handleAdd(e);
            case "remove" -> handleRemove(e);
            case "addtemp" -> handleAddTemp(e);
            case "settemp" -> handleSetTemp(e);
            case "extendtemp" -> handleExtendTemp(e);
            case "check" -> handleCheck(e);
            default -> e.getHook().editOriginal("Unknown whitelist command.").queue();
        }
    }

    @Override
    public void onUserContextInteraction(@NonNull UserContextInteractionEvent e) {
        String name = e.getName();
        switch (name) {
            case "Whitelist permanent" -> handleContextPermanent(e);
            case "Whitelist temporär", "Whitelist temporary" -> handleContextTemp(e);
            case "Whitelist verlängern", "Extend whitelist" -> handleContextExtend(e);
            case "Whitelist entfernen", "Remove from whitelist" -> handleContextRemove(e);
            default -> {}
        }
    }

    private void handleContextPermanent(@NonNull UserContextInteractionEvent e) {
        User targetUser = e.getTarget();
        String targetUserId = targetUser.getId();
        String mappedName = accountHandler.getMinecraftUsername(targetUserId);

        if (mappedName != null && !mappedName.isBlank()) {
            e.deferReply(true).queue();
            executeAddPlayer(e.getHook(), e.getGuild(), e.getUser(), mappedName, targetUserId, null);
        } else {
            Modal modal = Modal.create("wl-context-perm:" + targetUserId, msg("discord.whitelist.context.modal_permanent_title"))
                    .addComponents(Label.of(
                            msg("discord.whitelist.context.player_name_label"),
                            TextInput.create("minecraftName", TextInputStyle.SHORT)
                                    .setPlaceholder(msg("discord.whitelist.context.player_name_placeholder"))
                                    .setRequired(true)
                                    .setMinLength(1)
                                    .setMaxLength(32)
                                    .build()
                    ))
                    .build();
            e.replyModal(modal).queue();
        }
    }

    private void handleContextTemp(@NonNull UserContextInteractionEvent e) {
        User targetUser = e.getTarget();
        String targetUserId = targetUser.getId();
        String mappedName = accountHandler.getMinecraftUsername(targetUserId);

        if (mappedName != null && !mappedName.isBlank()) {
            Modal modal = Modal.create("wl-context-temp:" + targetUserId + ":" + mappedName, msg("discord.whitelist.context.modal_temp_title"))
                    .addComponents(Label.of(
                            msg("discord.whitelist.context.duration_label"),
                            TextInput.create("duration", TextInputStyle.SHORT)
                                    .setPlaceholder(msg("discord.whitelist.context.duration_placeholder"))
                                    .setRequired(true)
                                    .build()
                    ))
                    .build();
            e.replyModal(modal).queue();
        } else {
            Modal modal = Modal.create("wl-context-temp:" + targetUserId, msg("discord.whitelist.context.modal_temp_title"))
                    .addComponents(
                            Label.of(
                                    msg("discord.whitelist.context.player_name_label"),
                                    TextInput.create("minecraftName", TextInputStyle.SHORT)
                                            .setPlaceholder(msg("discord.whitelist.context.player_name_placeholder"))
                                            .setRequired(true)
                                            .setMinLength(1)
                                            .setMaxLength(32)
                                            .build()
                            ),
                            Label.of(
                                    msg("discord.whitelist.context.duration_label"),
                                    TextInput.create("duration", TextInputStyle.SHORT)
                                            .setPlaceholder(msg("discord.whitelist.context.duration_placeholder"))
                                            .setRequired(true)
                                            .build()
                            )
                    )
                    .build();
            e.replyModal(modal).queue();
        }
    }

    private void handleContextExtend(@NonNull UserContextInteractionEvent e) {
        User targetUser = e.getTarget();
        String targetUserId = targetUser.getId();
        String mappedName = accountHandler.getMinecraftUsername(targetUserId);

        if (mappedName != null && !mappedName.isBlank()) {
            Modal modal = Modal.create("wl-context-extend:" + targetUserId + ":" + mappedName, msg("discord.whitelist.context.modal_extend_title"))
                    .addComponents(Label.of(
                            msg("discord.whitelist.context.duration_label"),
                            TextInput.create("duration", TextInputStyle.SHORT)
                                    .setPlaceholder(msg("discord.whitelist.context.duration_placeholder"))
                                    .setRequired(true)
                                    .build()
                    ))
                    .build();
            e.replyModal(modal).queue();
        } else {
            Modal modal = Modal.create("wl-context-extend:" + targetUserId, msg("discord.whitelist.context.modal_extend_title"))
                    .addComponents(
                            Label.of(
                                    msg("discord.whitelist.context.player_name_label"),
                                    TextInput.create("minecraftName", TextInputStyle.SHORT)
                                            .setPlaceholder(msg("discord.whitelist.context.player_name_placeholder"))
                                            .setRequired(true)
                                            .setMinLength(1)
                                            .setMaxLength(32)
                                            .build()
                            ),
                            Label.of(
                                    msg("discord.whitelist.context.duration_label"),
                                    TextInput.create("duration", TextInputStyle.SHORT)
                                            .setPlaceholder(msg("discord.whitelist.context.duration_placeholder"))
                                            .setRequired(true)
                                            .build()
                            )
                    )
                    .build();
            e.replyModal(modal).queue();
        }
    }

    private void handleContextRemove(@NonNull UserContextInteractionEvent e) {
        User targetUser = e.getTarget();
        String targetUserId = targetUser.getId();
        String mappedName = accountHandler.getMinecraftUsername(targetUserId);

        if (mappedName != null && !mappedName.isBlank()) {
            e.deferReply(true).queue();
            executeRemovePlayer(e.getHook(), e.getGuild(), e.getUser(), mappedName);
        } else {
            Modal modal = Modal.create("wl-context-remove:" + targetUserId, msg("discord.whitelist.context.modal_remove_title"))
                    .addComponents(Label.of(
                            msg("discord.whitelist.context.player_name_label"),
                            TextInput.create("minecraftName", TextInputStyle.SHORT)
                                    .setPlaceholder(msg("discord.whitelist.context.player_name_placeholder"))
                                    .setRequired(true)
                                    .setMinLength(1)
                                    .setMaxLength(32)
                                    .build()
                    ))
                    .build();
            e.replyModal(modal).queue();
        }
    }

    @Override
    public void onModalInteraction(@NonNull ModalInteractionEvent e) {
        String modalId = e.getModalId();
        if (modalId == null || !modalId.startsWith("wl-context-")) {
            return;
        }

        e.deferReply(true).queue();

        if (modalId.startsWith("wl-context-perm:")) {
            String targetUserId = modalId.substring("wl-context-perm:".length());
            String minecraftName = e.getValue("minecraftName") != null ? e.getValue("minecraftName").getAsString().trim() : "";
            if (minecraftName.isBlank()) {
                replySimple(e.getHook(), msg("discord.whitelist.generic.player_name_required"), false, null, null, null, null, null);
                return;
            }
            executeAddPlayer(e.getHook(), e.getGuild(), e.getUser(), minecraftName, targetUserId, null);
        } else if (modalId.startsWith("wl-context-temp:")) {
            String rest = modalId.substring("wl-context-temp:".length());
            String targetUserId;
            String minecraftName;
            if (rest.contains(":")) {
                int colonIndex = rest.indexOf(':');
                targetUserId = rest.substring(0, colonIndex);
                minecraftName = rest.substring(colonIndex + 1);
            } else {
                targetUserId = rest;
                minecraftName = e.getValue("minecraftName") != null ? e.getValue("minecraftName").getAsString().trim() : "";
            }
            String durationStr = e.getValue("duration") != null ? e.getValue("duration").getAsString().trim() : "";
            long durationMs = DurationParser.parseMillis(durationStr);
            if (durationMs <= 0) {
                replySimple(e.getHook(), msg("discord.whitelist.temp.duration_invalid"), false, minecraftName, null, null, null, null);
                return;
            }
            executeAddTempPlayer(e.getHook(), e.getGuild(), e.getUser(), minecraftName, targetUserId, durationMs);
        } else if (modalId.startsWith("wl-context-extend:")) {
            String rest = modalId.substring("wl-context-extend:".length());
            String targetUserId;
            String minecraftName;
            if (rest.contains(":")) {
                int colonIndex = rest.indexOf(':');
                targetUserId = rest.substring(0, colonIndex);
                minecraftName = rest.substring(colonIndex + 1);
            } else {
                targetUserId = rest;
                minecraftName = e.getValue("minecraftName") != null ? e.getValue("minecraftName").getAsString().trim() : "";
            }
            String durationStr = e.getValue("duration") != null ? e.getValue("duration").getAsString().trim() : "";
            long durationMs = DurationParser.parseMillis(durationStr);
            if (durationMs <= 0) {
                replySimple(e.getHook(), msg("discord.whitelist.temp.duration_invalid"), false, minecraftName, null, null, null, null);
                return;
            }
            executeExtendTempPlayer(e.getHook(), e.getGuild(), e.getUser(), minecraftName, targetUserId, durationMs);
        } else if (modalId.startsWith("wl-context-remove:")) {
            String minecraftName = e.getValue("minecraftName") != null ? e.getValue("minecraftName").getAsString().trim() : "";
            if (minecraftName.isBlank()) {
                replySimple(e.getHook(), msg("discord.whitelist.generic.player_name_required"), false, null, null, null, null, null);
                return;
            }
            executeRemovePlayer(e.getHook(), e.getGuild(), e.getUser(), minecraftName);
        }
    }

    private void handleAdd(@NonNull SlashCommandInteractionEvent e) {
        String name = getRequiredString(e, "name");
        if (name == null) {
            replySimple(e, msg("discord.whitelist.generic.player_name_required"), false, null, null, null, null, null);
            return;
        }

        OptionMapping uuidOption = e.getOption("uuid");
        OptionMapping userOption = e.getOption("user");
        String discordUserId = userOption == null ? null : userOption.getAsUser().getId();
        if (uuidOption != null) {
            UUID uuid = parseUuid(uuidOption.getAsString(), e);
            if (uuid == null) {
                return;
            }

            runOnMainThread(() -> whitelistApi.addPlayer(uuid, name), success -> {
                if (success) {
                    accountHandler.matchAccount(name, discordUserId);
                    replyPlayerEmbed(e, msg("discord.whitelist.add.title_success"), msg("discord.whitelist.add.success", "name", name), true, name, uuid,
                            System.currentTimeMillis(), -1L, "Permanent");
                    logWhitelistAction(e, "add", name, uuid, true, "dauerhaft");
                } else {
                    replyPlayerEmbed(e, msg("discord.whitelist.add.title_failed"), msg("discord.whitelist.add.failed", "name", name), false, name, uuid,
                            null, null, "Permanent");
                    logWhitelistAction(e, "add", name, uuid, false, "dauerhaft");
                }
            });
            return;
        }

        CompletableFuture<Boolean> addFuture = whitelistApi.addPlayer(name);
        runAsyncAndReplyToDiscord(addFuture,
                success -> {
                    if (success) {
                        accountHandler.matchAccount(name, discordUserId);
                        replyPlayerEmbed(e, msg("discord.whitelist.add.title_success"), msg("discord.whitelist.add.success_name", "name", name), true, name, null,
                                null, null, "Resolved via Mojang");
                    } else {
                        replyPlayerEmbed(e, msg("discord.whitelist.add.title_failed"), msg("discord.whitelist.add.failed_name", "name", name), false, name, null,
                                null, null, "Resolved via Mojang");
                    }
                    logWhitelistAction(e, "add", name, null, success, "per Name");
                },
                error -> {
                    replySimple(e, msg("discord.whitelist.generic.player_resolve_failed", "name", name), false, null, null, null, null, "Mojang API error");
                    logWhitelistAction(e, "add", name, null, false, "by name (Error: " + error.getMessage() + ")");
                });
    }

    private void handleRemove(@NonNull SlashCommandInteractionEvent e) {
        String name = getRequiredString(e, "name");
        OptionMapping uuidOption = e.getOption("uuid");
        if (uuidOption != null) {
            UUID uuid = parseUuid(uuidOption.getAsString(), e);
            if (uuid == null) {
                return;
            }

            runOnMainThread(() -> whitelistApi.removePlayer(uuid), success -> {
                if (success) {
                    accountHandler.removeAccountAndKick(name, uuid, "discord.whitelist.kick_removed");
                    replyPlayerEmbed(e, msg("discord.whitelist.remove.title_success"), msg("discord.whitelist.remove.uuid_success", "uuid", uuid.toString()), true, null, uuid,
                            null, null, "UUID-based");
                } else {
                    replyPlayerEmbed(e, msg("discord.whitelist.remove.title_failed"), msg("discord.whitelist.remove.uuid_failed", "uuid", uuid.toString()), false, null, uuid,
                            null, null, "UUID-based");
                }
            });
            return;
        }

        if (name == null || name.trim().isEmpty()) {
            replySimple(e, msg("discord.whitelist.generic.player_or_uuid_required"), false, null, null, null, null, null);
            return;
        }

        runAsyncAndReplyToDiscord(whitelistApi.removePlayer(name),
                success -> {
                    if (success) {
                        accountHandler.removeAccountAndKick(name, null, "discord.whitelist.kick_removed");
                        replyPlayerEmbed(e, msg("discord.whitelist.remove.title_success"), msg("discord.whitelist.remove.success", "name", name), true, name, null,
                                null, null, "Name-based");
                    } else {
                        replyPlayerEmbed(e, msg("discord.whitelist.remove.title_failed"), msg("discord.whitelist.remove.failed", "name", name), false, name, null,
                                null, null, "Name-based");
                    }
                    logWhitelistAction(e, "remove", name, null, success, "per Name");
                },
                error -> {
                    replySimple(e, msg("discord.whitelist.generic.player_resolve_failed", "name", name), false, null, null, null, null, "Mojang API error");
                    logWhitelistAction(e, "remove", name, null, false, "by name (Error: " + error.getMessage() + ")");
                });
    }

    private void handleAddTemp(@NonNull SlashCommandInteractionEvent e) {
        String name = getRequiredString(e, "name");
        OptionMapping uuidOption = e.getOption("uuid");
        OptionMapping userOption = e.getOption("user");
        String discordUserId = userOption == null ? null : userOption.getAsUser().getId();

        long durationMs = parseDurationMs(e);
        if (durationMs <= 0) {
            replySimple(e, msg("discord.whitelist.generic.duration_invalid"), false, null, null, null, null, "Duration invalid");
            return;
        }

        if (uuidOption != null) {
            UUID uuid = parseUuid(uuidOption.getAsString(), e);
            if (uuid == null) {
                return;
            }
            runOnMainThread(() -> whitelistApi.addPlayerTemp(uuid, name == null ? "" : name, durationMs), success -> {
                if (success) {
                    accountHandler.matchAccount(name == null ? uuid.toString() : name, discordUserId);
                    replyPlayerEmbed(e, msg("discord.whitelist.temp.title_add_success"), msg("discord.whitelist.temp.add_success", "name", name == null ? uuid.toString() : name, "duration", formatMinutes(durationMs)), true, name == null ? uuid.toString() : name, uuid,
                            System.currentTimeMillis(), System.currentTimeMillis() + durationMs, formatMinutes(durationMs));
                    logWhitelistAction(e, "addtemp", name, uuid, true, buildTempLogDetails("addtemp", durationMs, uuid));
                } else {
                    replyPlayerEmbed(e, msg("discord.whitelist.temp.title_add_failed"), msg("discord.whitelist.temp.add_failed", "name", name == null ? uuid.toString() : name, "duration", formatMinutes(durationMs)), false, name == null ? uuid.toString() : name, uuid,
                            null, null, formatMinutes(durationMs));
                    logWhitelistAction(e, "addtemp", name, uuid, false, formatMinutes(durationMs));
                }
            });
            return;
        }

        if (name == null || name.trim().isEmpty()) {
            replySimple(e, msg("discord.whitelist.generic.player_or_uuid_required"), false, null, null, null, null, null);
            return;
        }

        runAsyncAndReplyToDiscord(UUIDUtil.getOnlineUuidAsync(name), uuid -> runOnMainThread(() -> whitelistApi.addPlayerTemp(uuid, name, durationMs), success -> {
            if (success) {
                accountHandler.matchAccount(name, discordUserId);
                replyPlayerEmbed(e, msg("discord.whitelist.temp.title_add_success"), msg("discord.whitelist.temp.add_success", "name", name, "duration", formatMinutes(durationMs)), true, name, uuid,
                        System.currentTimeMillis(), System.currentTimeMillis() + durationMs, formatMinutes(durationMs));
                logWhitelistAction(e, "addtemp", name, uuid, true, buildTempLogDetails("addtemp", durationMs, uuid));
            } else {
                replyPlayerEmbed(e, msg("discord.whitelist.temp.title_add_failed"), msg("discord.whitelist.temp.add_failed", "name", name, "duration", formatMinutes(durationMs)), false, name, uuid,
                        null, null, formatMinutes(durationMs));
                logWhitelistAction(e, "addtemp", name, uuid, false, formatMinutes(durationMs));
            }
        }), error -> {
            replySimple(e, msg("discord.whitelist.generic.player_resolve_failed", "name", name), false, null, null, null, null, "Mojang API error");
            logWhitelistAction(e, "addtemp", name, null, false, "Error: " + error.getMessage());
        });
    }

    private void handleSetTemp(@NonNull SlashCommandInteractionEvent e) {
        String name = getRequiredString(e, "name");
        OptionMapping uuidOption = e.getOption("uuid");

        long durationMs = parseDurationMs(e);
        if (durationMs <= 0) {
            replySimple(e, msg("discord.whitelist.generic.duration_invalid"), false, null, null, null, null, "Duration invalid");
            return;
        }

        if (uuidOption != null) {
            UUID uuid = parseUuid(uuidOption.getAsString(), e);
            if (uuid == null) {
                return;
            }
            runOnMainThread(() -> whitelistApi.setPlayerTemp(uuid, durationMs), success -> {
                if (success) {
                    replyPlayerEmbed(e, msg("discord.whitelist.temp.title_set_success"), msg("discord.whitelist.temp.set_success", "name", name == null ? uuid.toString() : name, "duration", formatMinutes(durationMs)), true, name == null ? uuid.toString() : name, uuid,
                            System.currentTimeMillis(), System.currentTimeMillis() + durationMs, formatMinutes(durationMs));
                    logWhitelistAction(e, "settemp", name, uuid, true, buildTempLogDetails("settemp", durationMs, uuid));
                } else {
                    replyPlayerEmbed(e, msg("discord.whitelist.temp.title_set_failed"), msg("discord.whitelist.temp.set_failed", "name", name == null ? uuid.toString() : name, "duration", formatMinutes(durationMs)), false, name == null ? uuid.toString() : name, uuid,
                            null, null, formatMinutes(durationMs));
                    logWhitelistAction(e, "settemp", name, uuid, false, formatMinutes(durationMs));
                }
            });
            return;
        }

        if (name == null || name.trim().isEmpty()) {
            replySimple(e, msg("discord.whitelist.generic.player_or_uuid_required"), false, null, null, null, null, null);
            return;
        }

        runAsyncAndReplyToDiscord(UUIDUtil.getOnlineUuidAsync(name), uuid -> runOnMainThread(() -> whitelistApi.setPlayerTemp(uuid, durationMs), success -> {
            if (success) {
                replyPlayerEmbed(e, msg("discord.whitelist.temp.title_set_success"), msg("discord.whitelist.temp.set_success", "name", name, "duration", formatMinutes(durationMs)), true, name, uuid,
                        System.currentTimeMillis(), System.currentTimeMillis() + durationMs, formatMinutes(durationMs));
                logWhitelistAction(e, "settemp", name, uuid, true, buildTempLogDetails("settemp", durationMs, uuid));
            } else {
                replyPlayerEmbed(e, msg("discord.whitelist.temp.title_set_failed"), msg("discord.whitelist.temp.set_failed", "name", name, "duration", formatMinutes(durationMs)), false, name, uuid,
                        null, null, formatMinutes(durationMs));
                logWhitelistAction(e, "settemp", name, uuid, false, formatMinutes(durationMs));
            }
        }), error -> {
            replySimple(e, msg("discord.whitelist.generic.player_resolve_failed", "name", name), false, null, null, null, null, "Mojang API error");
            logWhitelistAction(e, "settemp", name, null, false, "Error: " + error.getMessage());
        });
    }

    private void handleExtendTemp(@NonNull SlashCommandInteractionEvent e) {
        String name = getRequiredString(e, "name");
        OptionMapping uuidOption = e.getOption("uuid");

        long durationMs = parseDurationMs(e);
        if (durationMs <= 0) {
            replySimple(e, msg("discord.whitelist.generic.duration_invalid"), false, null, null, null, null, "Duration invalid");
            return;
        }

        if (uuidOption != null) {
            UUID uuid = parseUuid(uuidOption.getAsString(), e);
            if (uuid == null) {
                return;
            }
            runOnMainThread(() -> whitelistApi.extendPlayerTemp(uuid, durationMs), success -> {
                if (success) {
                    replyPlayerEmbed(e, msg("discord.whitelist.temp.title_extend_success"), msg("discord.whitelist.temp.extend_success", "name", name == null ? uuid.toString() : name, "duration", "+" + formatMinutes(durationMs)), true, name == null ? uuid.toString() : name, uuid,
                            System.currentTimeMillis(), System.currentTimeMillis() + durationMs, "+" + formatMinutes(durationMs));
                    logWhitelistAction(e, "extendtemp", name, uuid, true, buildTempLogDetails("extendtemp", durationMs, uuid));
                } else {
                    replyPlayerEmbed(e, msg("discord.whitelist.temp.title_extend_failed"), msg("discord.whitelist.temp.extend_failed", "name", name == null ? uuid.toString() : name, "duration", "+" + formatMinutes(durationMs)), false, name == null ? uuid.toString() : name, uuid,
                            null, null, "+" + formatMinutes(durationMs));
                    logWhitelistAction(e, "extendtemp", name, uuid, false, "+" + formatMinutes(durationMs));
                }
            });
            return;
        }

        if (name == null || name.trim().isEmpty()) {
            replySimple(e, msg("discord.whitelist.generic.player_or_uuid_required"), false, null, null, null, null, null);
            return;
        }

        runAsyncAndReplyToDiscord(UUIDUtil.getOnlineUuidAsync(name), uuid -> runOnMainThread(() -> whitelistApi.extendPlayerTemp(uuid, durationMs), success -> {
            if (success) {
                replyPlayerEmbed(e, msg("discord.whitelist.temp.title_extend_success"), msg("discord.whitelist.temp.extend_success", "name", name, "duration", "+" + formatMinutes(durationMs)), true, name, uuid,
                        System.currentTimeMillis(), System.currentTimeMillis() + durationMs, "+" + formatMinutes(durationMs));
                logWhitelistAction(e, "extendtemp", name, uuid, true, buildTempLogDetails("extendtemp", durationMs, uuid));
            } else {
                replyPlayerEmbed(e, msg("discord.whitelist.temp.title_extend_failed"), msg("discord.whitelist.temp.extend_failed", "name", name, "duration", "+" + formatMinutes(durationMs)), false, name, uuid,
                        null, null, "+" + formatMinutes(durationMs));
                logWhitelistAction(e, "extendtemp", name, uuid, false, "+" + formatMinutes(durationMs));
            }
        }), error -> {
            replySimple(e, msg("discord.whitelist.generic.player_resolve_failed", "name", name), false, null, null, null, null, "Mojang API error");
            logWhitelistAction(e, "extendtemp", name, null, false, "Error: " + error.getMessage());
        });
    }

    private void handleCheck(@NonNull SlashCommandInteractionEvent e) {
        String name = getRequiredString(e, "name");
        OptionMapping uuidOption = e.getOption("uuid");

        if (uuidOption != null) {
            UUID uuid = parseUuid(uuidOption.getAsString(), e);
            if (uuid == null) {
                return;
            }

            runOnMainThread(() -> whitelistApi.isWhitelisted(uuid), whitelisted -> {
                if (whitelisted) {
                    fetchEntryDetailsAndReply(e, uuid, null, true, msg("discord.whitelist.check.uuid_whitelisted", "uuid", uuid.toString()));
                } else {
                    replyPlayerEmbed(e, msg("discord.whitelist.check.title_not_whitelisted"), msg("discord.whitelist.check.uuid_not_whitelisted", "uuid", uuid.toString()), false, null, uuid,
                            null, null, "Status: disabled");
                }
                logWhitelistAction(e, "check", null, uuid, whitelisted, "UUID status");
            });
            return;
        }

        if (name == null || name.trim().isEmpty()) {
            replySimple(e, msg("discord.whitelist.generic.player_or_uuid_required"), false, null, null, null, null, null);
            return;
        }

        runAsyncAndReplyToDiscord(whitelistApi.isWhitelisted(name),
                whitelisted -> {
                    if (whitelisted) {
                        resolveNameToUuid(name, uuid -> {
                            if (uuid == null) {
                                replySimple(e, msg("discord.whitelist.generic.player_resolve_failed", "name", name), false, name, null, null, null, "Mojang API error");
                                return;
                            }
                            fetchEntryDetailsAndReply(e, uuid, name, true, msg("discord.whitelist.check.whitelisted", "name", name));
                        });
                    } else {
                        replyPlayerEmbed(e, msg("discord.whitelist.check.title_not_whitelisted"), msg("discord.whitelist.check.not_whitelisted", "name", name), false, name, null,
                                null, null, "Status: disabled");
                    }
                    logWhitelistAction(e, "check", name, null, whitelisted, "Name status");
                },
                error -> {
                    replySimple(e, msg("discord.whitelist.generic.player_resolve_failed", "name", name), false, null, null, null, null, "Mojang API error");
                    logWhitelistAction(e, "check", name, null, false, "Name status (Error: " + error.getMessage() + ")");
                });
    }

    private <T> void runOnMainThread(java.util.function.Supplier<T> action, java.util.function.Consumer<T> onResult) {
        Bukkit.getScheduler().runTask(MWLConnect.getPlugin(MWLConnect.class), () -> {
            T result = action.get();
            onResult.accept(result);
        });
    }

    private <T> void runAsyncAndReplyToDiscord(@NonNull CompletableFuture<T> future, java.util.function.Consumer<T> onSuccess, java.util.function.Consumer<Throwable> onError) {
        CompletableFuture<T> timeoutFuture = future.orTimeout(15, TimeUnit.SECONDS);
        timeoutFuture.whenComplete((result, error) -> {
            if (error != null) {
                onError.accept(error);
                return;
            }
            onSuccess.accept(result);
        });
    }

    private void logWhitelistAction(@NonNull SlashCommandInteractionEvent e, @NonNull String action, String name, UUID uuid, boolean success, String details) {
        logWhitelistAction(e.getGuild(), e.getUser(), action, name, uuid, success, details);
    }

    private void logWhitelistAction(Guild guild, User actor, String action, String name, UUID uuid, boolean success, String details) {
        if (guild == null) {
            return;
        }

        String guildId = guild.getId();
        String logChannelId = new SetupListener(messages).getChannelId(guildId, "LogChannel");
        if (logChannelId == null || logChannelId.isBlank()) {
            return;
        }

        TextChannel channel = guild.getTextChannelById(logChannelId);
        if (channel == null) {
            return;
        }

        String playerText = name != null ? name : (uuid != null ? uuid.toString() : msg("discord.whitelist.log.unknown"));
        String actorText = actor != null ? actor.getAsMention() : msg("discord.whitelist.generic.actor_unknown");
        String actionTitle = switch (action) {
            case "add" -> msg("discord.whitelist.log.add");
            case "remove" -> msg("discord.whitelist.log.remove");
            case "addtemp" -> msg("discord.whitelist.log.addtemp");
            case "settemp" -> msg("discord.whitelist.log.settemp");
            case "extendtemp" -> msg("discord.whitelist.log.extendtemp");
            case "check" -> msg("discord.whitelist.log.check");
            default -> action;
        };

        EmbedBuilder embed = new EmbedBuilder()
                .setTitle(success ? msg("discord.whitelist.log.title_success") : msg("discord.whitelist.log.title_failed"))
                .setColor(success ? new Color(26, 235, 113) : new Color(235, 26, 61))
                .addField(msg("discord.whitelist.log.action"), actionTitle, true)
                .addField(msg("discord.whitelist.log.actor"), actorText, true)
                .addField(msg("discord.whitelist.log.player"), playerText, true);

        if (uuid != null) {
            embed.addField(msg("discord.whitelist.log.uuid"), "`" + uuid + "`", true);
        }
        if (details != null && !details.isBlank() && !details.equals(msg("discord.whitelist.log.no_details"))) {
            embed.addField(msg("discord.whitelist.log.details"), details, false);
        }

        embed.setTimestamp(Instant.now());

        channel.sendMessageEmbeds(embed.build()).queue(null, failure -> {
        });
    }

    private void replySimple(@NonNull SlashCommandInteractionEvent e, @NonNull String message, boolean success,
                            String displayName, UUID uuid, Long addedAt, Long expiresAt, String details) {
        replySimple(e.getHook(), message, success, displayName, uuid, addedAt, expiresAt, details);
    }

    private void replySimple(@NonNull InteractionHook hook, @NonNull String message, boolean success,
                            String displayName, UUID uuid, Long addedAt, Long expiresAt, String details) {
        replyPlayerEmbed(hook, success ? msg("discord.whitelist.embed.status_success") : msg("discord.whitelist.embed.status_error"), message, success, displayName, uuid, addedAt, expiresAt, details);
    }

    private void replyPlayerEmbed(@NonNull SlashCommandInteractionEvent e, @NonNull String title,
                                 @NonNull String description, boolean success,
                                 String displayName, UUID uuid, Long addedAt, Long expiresAt, String details) {
        replyPlayerEmbed(e.getHook(), title, description, success, displayName, uuid, addedAt, expiresAt, details);
    }

    private void replyPlayerEmbed(@NonNull InteractionHook hook, @NonNull String title,
                                 @NonNull String description, boolean success,
                                 String displayName, UUID uuid, Long addedAt, Long expiresAt, String details) {
        EmbedBuilder builder = new EmbedBuilder()
                .setTitle(msg("discord.whitelist.embed.prefix") + " » " + title)
                .setDescription(description)
                .setColor(success ? new Color(26, 235, 113) : new Color(235, 26, 61))
                .setFooter(msg("discord.whitelist.embed.footer"))
                .setTimestamp(Instant.now());

        String playerName = displayName == null || displayName.isBlank() ? (uuid != null ? uuid.toString() : msg("discord.whitelist.embed.unknown")) : displayName;
        if (uuid != null || (displayName != null && !displayName.isBlank())) {
            builder.setThumbnail(AvatarUtil.getAvatarUrl(displayName, uuid));
        }

        builder.addField(msg("discord.whitelist.embed.player"), playerName, false);
        if (uuid != null) {
            builder.addField(msg("discord.whitelist.embed.uuid"), uuid.toString(), false);
        }
        if (addedAt != null) {
            builder.addField(msg("discord.whitelist.embed.added_at"), formatDateTime(addedAt), false);
        }
        if (expiresAt != null) {
            builder.addField(msg("discord.whitelist.embed.expires_at"), formatExpiryValue(expiresAt), false);
        }
        if (details != null && !details.isBlank()) {
            builder.addField(msg("discord.whitelist.embed.details"), details, false);
        }

        hook.editOriginalEmbeds(builder.build()).queue();
    }

    private void executeAddPlayer(InteractionHook hook, Guild guild, User actor, String name, String discordUserId, UUID directUuid) {
        if (directUuid != null) {
            runOnMainThread(() -> {
                boolean success = whitelistApi.addPlayer(directUuid, name);
                if (success && discordUserId != null) {
                    accountHandler.matchAccount(name, discordUserId);
                }
                return success;
            }, success -> {
                String details = success ? msg("discord.whitelist.embed.permanent") : null;
                replySimple(hook, success ? msg("discord.whitelist.add.success", "name", name) : msg("discord.whitelist.add.failed", "name", name),
                        success, name, directUuid, System.currentTimeMillis(), -1L, details);
                logWhitelistAction(guild, actor, "add", name, directUuid, success, details);
            });
            return;
        }

        runAsyncAndReplyToDiscord(whitelistApi.addPlayer(name),
                success -> {
                    if (success && discordUserId != null) {
                        accountHandler.matchAccount(name, discordUserId);
                    }
                    String details = success ? msg("discord.whitelist.embed.permanent") : null;
                    replySimple(hook, success ? msg("discord.whitelist.add.success_name", "name", name) : msg("discord.whitelist.add.failed_name", "name", name),
                            success, name, null, System.currentTimeMillis(), -1L, details);
                    logWhitelistAction(guild, actor, "add", name, null, success, details);
                },
                error -> {
                    replySimple(hook, msg("discord.whitelist.generic.player_resolve_failed", "name", name), false, null, null, null, null, "Mojang API error");
                    logWhitelistAction(guild, actor, "add", name, null, false, "by name (Error: " + error.getMessage() + ")");
                });
    }

    private void executeAddTempPlayer(InteractionHook hook, Guild guild, User actor, String name, String discordUserId, long durationMs) {
        runAsyncAndReplyToDiscord(UUIDUtil.getOnlineUuidAsync(name),
                uuid -> {
                    if (uuid == null) {
                        replySimple(hook, msg("discord.whitelist.generic.player_resolve_failed", "name", name), false, name, null, null, null, "Mojang API error");
                        logWhitelistAction(guild, actor, "addtemp", name, null, false, "UUID lookup failed");
                        return;
                    }
                    runOnMainThread(() -> {
                        boolean success = whitelistApi.addPlayerTemp(uuid, name, durationMs);
                        if (success && discordUserId != null) {
                            accountHandler.matchAccount(name, discordUserId);
                        }
                        return success;
                    }, success -> {
                        long expiresAt = System.currentTimeMillis() + durationMs;
                        String durationFormatted = formatMinutes(durationMs);
                        String details = success ? msg("discord.whitelist.embed.temporary") : null;
                        String logDetails = success ? buildTempLogDetails("addtemp", durationMs, uuid) : formatMinutes(durationMs);
                        replySimple(hook, success ? msg("discord.whitelist.temp.add_success", "name", name, "duration", durationFormatted) : msg("discord.whitelist.temp.add_failed", "name", name),
                                success, name, uuid, System.currentTimeMillis(), expiresAt, details);
                        logWhitelistAction(guild, actor, "addtemp", name, uuid, success, logDetails);
                    });
                },
                error -> {
                    replySimple(hook, msg("discord.whitelist.generic.player_resolve_failed", "name", name), false, name, null, null, null, "Mojang API error");
                    logWhitelistAction(guild, actor, "addtemp", name, null, false, "UUID lookup error");
                });
    }

    private void executeExtendTempPlayer(InteractionHook hook, Guild guild, User actor, String name, String discordUserId, long durationMs) {
        runAsyncAndReplyToDiscord(UUIDUtil.getOnlineUuidAsync(name),
                uuid -> {
                    if (uuid == null) {
                        replySimple(hook, msg("discord.whitelist.generic.player_resolve_failed", "name", name), false, name, null, null, null, "Mojang API error");
                        logWhitelistAction(guild, actor, "extendtemp", name, null, false, "UUID lookup failed");
                        return;
                    }
                    runOnMainThread(() -> {
                        boolean success = whitelistApi.extendPlayerTemp(uuid, durationMs);
                        if (success && discordUserId != null) {
                            accountHandler.matchAccount(name, discordUserId);
                        }
                        return success;
                    }, success -> {
                        String durationFormatted = formatMinutes(durationMs);
                        String details = success ? msg("discord.whitelist.embed.temporary") : null;
                        String logDetails = success ? buildTempLogDetails("extendtemp", durationMs, uuid) : "+" + durationFormatted;
                        replySimple(hook, success ? msg("discord.whitelist.temp.extend_success", "name", name, "duration", durationFormatted) : msg("discord.whitelist.temp.extend_failed", "name", name),
                                success, name, uuid, null, null, details);
                        logWhitelistAction(guild, actor, "extendtemp", name, uuid, success, logDetails);
                    });
                },
                error -> {
                    replySimple(hook, msg("discord.whitelist.generic.player_resolve_failed", "name", name), false, name, null, null, null, "Mojang API error");
                    logWhitelistAction(guild, actor, "extendtemp", name, null, false, "UUID lookup error");
                });
    }

    private void executeRemovePlayer(InteractionHook hook, Guild guild, User actor, String name) {
        runAsyncAndReplyToDiscord(whitelistApi.removePlayer(name),
                success -> {
                    if (success) {
                        accountHandler.removeAccountAndKick(name, null, "discord.whitelist.kick_removed");
                    }
                    replySimple(hook, success ? msg("discord.whitelist.remove.success", "name", name) : msg("discord.whitelist.remove.failed", "name", name),
                            success, name, null, null, null, null);
                    logWhitelistAction(guild, actor, "remove", name, null, success, null);
                },
                error -> {
                    replySimple(hook, msg("discord.whitelist.generic.player_resolve_failed", "name", name), false, null, null, null, null, "Mojang API error");
                    logWhitelistAction(guild, actor, "remove", name, null, false, "by name (Error: " + error.getMessage() + ")");
                });
    }

    private void fetchEntryDetailsAndReply(@NonNull SlashCommandInteractionEvent e, @NonNull UUID uuid, String name,
                                          boolean whitelisted, @NonNull String description) {
        runOnMainThread(() -> whitelistApi.getEntry(uuid).orElse(null), entry -> {
            String entryName = name;
            Long addedAt = null;
            Long expiresAt = null;
            boolean permanent = false;

            if (entry != null) {
                Object rawName = readField(entry, "name");
                if (rawName != null) {
                    entryName = rawName.toString();
                }
                Object rawAddedAt = readField(entry, "addedAt");
                if (rawAddedAt instanceof Number number) {
                    addedAt = number.longValue();
                }
                Object rawExpiresAt = readField(entry, "expiresAt");
                if (rawExpiresAt instanceof Number number) {
                    expiresAt = number.longValue();
                }
                Object rawPermanent = readField(entry, "permanent");
                if (rawPermanent instanceof Boolean bool) {
                    permanent = bool;
                }
            }

            String details = permanent ? msg("discord.whitelist.embed.permanent") : (expiresAt != null && expiresAt > 0 ? msg("discord.whitelist.embed.temporary") : msg("discord.whitelist.embed.status_success"));
            replyPlayerEmbed(e, whitelisted ? msg("discord.whitelist.check.title_whitelisted") : msg("discord.whitelist.check.title_not_whitelisted"),
                    description,
                    whitelisted,
                    entryName,
                    uuid,
                    addedAt,
                    expiresAt,
                    details);
        });
    }

    private Long readExpiresAt(@NonNull UUID uuid) {
        try {
            Object entry = whitelistApi.getEntry(uuid).orElse(null);
            if (entry == null) {
                return null;
            }
            Object raw = readField(entry, "expiresAt");
            if (raw instanceof Number number && number.longValue() > 0) {
                return number.longValue();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String buildTempLogDetails(@NonNull String action, long durationMs, UUID uuid) {
        Long expiresAt = uuid == null ? null : readExpiresAt(uuid);
        boolean extend = "extendtemp".equals(action);
        StringBuilder sb = new StringBuilder();
        if (extend) {
            sb.append(msg("discord.whitelist.log.extended_by")).append(": +").append(formatMinutes(durationMs));
        } else {
            sb.append(msg("discord.whitelist.log.duration")).append(": ").append(formatMinutes(durationMs));
            if (expiresAt == null) {
                expiresAt = System.currentTimeMillis() + durationMs;
            }
        }
        if (expiresAt != null) {
            sb.append('\n').append(msg("discord.whitelist.log.new_expiry")).append(": ").append(formatDateTime(expiresAt));
            long remaining = expiresAt - System.currentTimeMillis();
            if (remaining > 0) {
                sb.append('\n').append(msg("discord.whitelist.log.new_remaining")).append(": ").append(formatMinutes(remaining));
            }
        }
        return sb.toString();
    }

    private void resolveNameToUuid(@NonNull String name, java.util.function.Consumer<UUID> onResolved) {
        runAsyncAndReplyToDiscord(UUIDUtil.getOnlineUuidAsync(name), onResolved, error -> onResolved.accept(null));
    }

    private Object readField(@NonNull Object instance, @NonNull String fieldName) {
        try {
            Field field = instance.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return field.get(instance);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private String msg(String path, String... placeholders) {
        return messages.get(path, placeholders);
    }

    private String formatDateTime(long epochMilli) {
        return DurationParser.formatDiscordTimestamp(epochMilli);
    }

    private String formatExpiryValue(long expiresAt) {
        if (expiresAt <= 0) {
            return msg("discord.whitelist.embed.permanent");
        }
        return DurationParser.formatDiscordTimestamp(expiresAt);
    }

    private String getRequiredString(@NonNull SlashCommandInteractionEvent e, @NonNull String optionName) {
        OptionMapping option = e.getOption(optionName);
        return option == null ? null : option.getAsString();
    }

    private UUID parseUuid(String value, @NonNull SlashCommandInteractionEvent e) {
        if (value == null || value.trim().isEmpty()) {
            replySimple(e, msg("discord.whitelist.generic.uuid_required"), false, null, null, null, null, "UUID missing");
            return null;
        }

        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException ex) {
            replySimple(e, msg("discord.whitelist.generic.uuid_invalid", "value", value), false, null, null, null, null, "UUID format invalid");
            return null;
        }
    }

    private long parseDurationMs(@NonNull SlashCommandInteractionEvent e) {
        OptionMapping option = e.getOption("duration");
        if (option == null) {
            return -1L;
        }

        return DurationParser.parseMillis(option.getAsString());
    }

    private String formatMinutes(long durationMs) {
        long seconds = durationMs / 1_000L;
        long days = seconds / 86_400L;
        seconds %= 86_400L;
        long hours = seconds / 3_600L;
        seconds %= 3_600L;
        long minutes = seconds / 60L;
        seconds %= 60L;

        StringBuilder result = new StringBuilder();
        if (days > 0) result.append(days).append('d').append(' ');
        if (hours > 0) result.append(hours).append('h').append(' ');
        if (minutes > 0) result.append(minutes).append('m').append(' ');
        if (seconds > 0 || result.isEmpty()) result.append(seconds).append('s');
        return result.toString().trim();
    }
}
