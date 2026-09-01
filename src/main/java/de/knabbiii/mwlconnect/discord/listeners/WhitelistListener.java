package de.knabbiii.mwlconnect.discord.listeners;

import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import de.knabbiii.mwlconnect.utils.AccountHandler;
import de.knabbiii.mwlconnect.utils.DurationParser;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import me.truec0der.mwhitelist.util.UUIDUtil;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import org.bukkit.Bukkit;
import org.jspecify.annotations.NonNull;

import java.awt.Color;
import java.lang.reflect.Field;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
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
                    logWhitelistAction(e, "addtemp", name, uuid, true, formatMinutes(durationMs));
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

        runAsyncAndReplyToDiscord(UUIDUtil.getOnlineUuidAsync(name), uuid -> {
            runOnMainThread(() -> whitelistApi.addPlayerTemp(uuid, name, durationMs), success -> {
                if (success) {
                    accountHandler.matchAccount(name, discordUserId);
                    replyPlayerEmbed(e, msg("discord.whitelist.temp.title_add_success"), msg("discord.whitelist.temp.add_success", "name", name, "duration", formatMinutes(durationMs)), true, name, uuid,
                            System.currentTimeMillis(), System.currentTimeMillis() + durationMs, formatMinutes(durationMs));
                    logWhitelistAction(e, "addtemp", name, uuid, true, formatMinutes(durationMs));
                } else {
                    replyPlayerEmbed(e, msg("discord.whitelist.temp.title_add_failed"), msg("discord.whitelist.temp.add_failed", "name", name, "duration", formatMinutes(durationMs)), false, name, uuid,
                            null, null, formatMinutes(durationMs));
                    logWhitelistAction(e, "addtemp", name, uuid, false, formatMinutes(durationMs));
                }
            });
        }, error -> {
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
                    logWhitelistAction(e, "settemp", name, uuid, true, formatMinutes(durationMs));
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

        runAsyncAndReplyToDiscord(UUIDUtil.getOnlineUuidAsync(name), uuid -> {
            runOnMainThread(() -> whitelistApi.setPlayerTemp(uuid, durationMs), success -> {
                if (success) {
                    replyPlayerEmbed(e, msg("discord.whitelist.temp.title_set_success"), msg("discord.whitelist.temp.set_success", "name", name, "duration", formatMinutes(durationMs)), true, name, uuid,
                            System.currentTimeMillis(), System.currentTimeMillis() + durationMs, formatMinutes(durationMs));
                    logWhitelistAction(e, "settemp", name, uuid, true, formatMinutes(durationMs));
                } else {
                    replyPlayerEmbed(e, msg("discord.whitelist.temp.title_set_failed"), msg("discord.whitelist.temp.set_failed", "name", name, "duration", formatMinutes(durationMs)), false, name, uuid,
                            null, null, formatMinutes(durationMs));
                    logWhitelistAction(e, "settemp", name, uuid, false, formatMinutes(durationMs));
                }
            });
        }, error -> {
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
                    logWhitelistAction(e, "extendtemp", name, uuid, true, "+" + formatMinutes(durationMs));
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

        runAsyncAndReplyToDiscord(UUIDUtil.getOnlineUuidAsync(name), uuid -> {
            runOnMainThread(() -> whitelistApi.extendPlayerTemp(uuid, durationMs), success -> {
                if (success) {
                    replyPlayerEmbed(e, msg("discord.whitelist.temp.title_extend_success"), msg("discord.whitelist.temp.extend_success", "name", name, "duration", "+" + formatMinutes(durationMs)), true, name, uuid,
                            System.currentTimeMillis(), System.currentTimeMillis() + durationMs, "+" + formatMinutes(durationMs));
                    logWhitelistAction(e, "extendtemp", name, uuid, true, "+" + formatMinutes(durationMs));
                } else {
                    replyPlayerEmbed(e, msg("discord.whitelist.temp.title_extend_failed"), msg("discord.whitelist.temp.extend_failed", "name", name, "duration", "+" + formatMinutes(durationMs)), false, name, uuid,
                            null, null, "+" + formatMinutes(durationMs));
                    logWhitelistAction(e, "extendtemp", name, uuid, false, "+" + formatMinutes(durationMs));
                }
            });
        }, error -> {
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
        if (e.getGuild() == null) {
            return;
        }

        String guildId = e.getGuild().getId();
        String logChannelId = new SetupListener(messages).getChannelId(guildId, "LogChannel");
        if (logChannelId == null || logChannelId.isBlank()) {
            return;
        }

        TextChannel channel = e.getJDA().getGuildById(guildId) == null
                ? null
                : e.getJDA().getGuildById(guildId).getTextChannelById(logChannelId);
        if (channel == null) {
            return;
        }

        String playerText = name != null ? name : (uuid != null ? uuid.toString() : msg("discord.whitelist.log.unknown"));
        String actor = e.getUser() != null ? e.getUser().getAsMention() : msg("discord.whitelist.generic.actor_unknown");
        String actionTitle = switch (action) {
            case "add" -> msg("discord.whitelist.log.add");
            case "remove" -> msg("discord.whitelist.log.remove");
            case "addtemp" -> msg("discord.whitelist.log.addtemp");
            case "settemp" -> msg("discord.whitelist.log.settemp");
            case "extendtemp" -> msg("discord.whitelist.log.extendtemp");
            case "check" -> msg("discord.whitelist.log.check");
            default -> action;
        };

        MessageEmbed embed = new EmbedBuilder()
                .setTitle(success ? msg("discord.whitelist.log.title_success") : msg("discord.whitelist.log.title_failed"))
                .setDescription("**" + msg("discord.whitelist.log.action") + ":** " + actionTitle)
                .setColor(success ? java.awt.Color.GREEN.getRGB() : java.awt.Color.RED.getRGB())
                .addField(msg("discord.whitelist.log.actor"), actor, false)
                .addField(msg("discord.whitelist.log.player"), playerText, false)
                .addField(msg("discord.whitelist.log.uuid"), uuid != null ? uuid.toString() : msg("discord.whitelist.log.no_uuid"), false)
                .addField(msg("discord.whitelist.log.result"), success ? msg("discord.whitelist.log.success") : msg("discord.whitelist.log.failed"), false)
                .addField(msg("discord.whitelist.log.details"), details == null || details.isBlank() ? msg("discord.whitelist.log.no_details") : details, false)
                .setFooter(msg("discord.whitelist.log.footer"))
                .setTimestamp(java.time.Instant.now())
                .build();

        channel.sendMessageEmbeds(embed).queue(null, failure -> {
        });
    }

    private void replySimple(@NonNull SlashCommandInteractionEvent e, @NonNull String message, boolean success,
                            String displayName, UUID uuid, Long addedAt, Long expiresAt, String details) {
        replyPlayerEmbed(e, success ? msg("discord.whitelist.embed.status_success") : msg("discord.whitelist.embed.status_error"), message, success, displayName, uuid, addedAt, expiresAt, details);
    }

    private void replyPlayerEmbed(@NonNull SlashCommandInteractionEvent e, @NonNull String title,
                                 @NonNull String description, boolean success,
                                 String displayName, UUID uuid, Long addedAt, Long expiresAt, String details) {
        EmbedBuilder builder = new EmbedBuilder()
                .setTitle(msg("discord.whitelist.embed.prefix") + " » " + title)
                .setDescription(description)
                .setColor(success ? new Color(26, 235, 113) : new Color(235, 26, 61))
                .setFooter(msg("discord.whitelist.embed.footer"))
                .setTimestamp(Instant.now());

        String playerName = displayName == null || displayName.isBlank() ? (uuid != null ? uuid.toString() : msg("discord.whitelist.embed.unknown")) : displayName;
        if (uuid != null) {
            builder.setThumbnail("https://mc-heads.net/avatar/" + uuid + "/128");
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

        e.getHook().editOriginalEmbeds(builder.build()).queue();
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

    private void resolveNameToUuid(@NonNull String name, java.util.function.Consumer<UUID> onResolved) {
        runAsyncAndReplyToDiscord(UUIDUtil.getOnlineUuidAsync(name), onResolved, error -> {
            onResolved.accept(null);
        });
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
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss").withZone(ZoneId.systemDefault());
        return formatter.format(Instant.ofEpochMilli(epochMilli));
    }

    private String formatExpiryValue(long expiresAt) {
        if (expiresAt <= 0) {
            return msg("discord.whitelist.embed.permanent");
        }
        return formatDateTime(expiresAt);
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
