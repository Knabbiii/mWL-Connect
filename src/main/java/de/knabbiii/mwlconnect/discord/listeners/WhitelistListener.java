package de.knabbiii.mwlconnect.discord.listeners;

import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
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
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class WhitelistListener extends ListenerAdapter {
    private final Messages messages;
    private final WhitelistAPI whitelistApi;

    public WhitelistListener(Messages messages, WhitelistAPI whitelistApi) {
        this.messages = messages;
        this.whitelistApi = whitelistApi;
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

        switch (e.getSubcommandName()) {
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
            replySimple(e, "Bitte gib einen Spielername an.", false, null, null, null, null, null);
            return;
        }

        OptionMapping uuidOption = e.getOption("uuid");
        if (uuidOption != null) {
            UUID uuid = parseUuid(uuidOption.getAsString(), e);
            if (uuid == null) {
                return;
            }

            runOnMainThread(() -> whitelistApi.addPlayer(uuid, name), success -> {
                if (success) {
                    replyPlayerEmbed(e, "Whitelist hinzugefügt", "Spieler wurde dauerhaft zur Whitelist hinzugefügt.", true, name, uuid,
                            System.currentTimeMillis(), -1L, "Dauerhaft");
                    logWhitelistAction(e, "add", name, uuid, true, "dauerhaft");
                } else {
                    replyPlayerEmbed(e, "Whitelist nicht hinzugefügt", "Spieler konnte nicht zur Whitelist hinzugefügt werden.", false, name, uuid,
                            null, null, "Dauerhaft");
                    logWhitelistAction(e, "add", name, uuid, false, "dauerhaft");
                }
            });
            return;
        }

        CompletableFuture<Boolean> addFuture = whitelistApi.addPlayer(name);
        runAsyncAndReplyToDiscord(addFuture,
                success -> {
                    if (success) {
                        replyPlayerEmbed(e, "Whitelist hinzugefügt", "Spieler wurde per Name zur Whitelist hinzugefügt.", true, name, null,
                                null, null, "Aufgelöst via Mojang");
                    } else {
                        replyPlayerEmbed(e, "Whitelist nicht hinzugefügt", "Spieler konnte nicht zur Whitelist hinzugefügt werden.", false, name, null,
                                null, null, "Aufgelöst via Mojang");
                    }
                    logWhitelistAction(e, "add", name, null, success, "per Name");
                },
                error -> {
                    replySimple(e, "Fehler beim Auflösen des Spielers `" + name + "`.", false, null, null, null, null, "Mojang-API-Fehler");
                    logWhitelistAction(e, "add", name, null, false, "per Name (Fehler: " + error.getMessage() + ")");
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
                    replyPlayerEmbed(e, "Whitelist entfernt", "UUID wurde erfolgreich von der Whitelist entfernt.", true, null, uuid,
                            null, null, "UUID-basiert");
                } else {
                    replyPlayerEmbed(e, "Nicht gefunden", "UUID ist derzeit nicht auf der Whitelist.", false, null, uuid,
                            null, null, "UUID-basiert");
                }
            });
            return;
        }

        if (name == null || name.trim().isEmpty()) {
            replySimple(e, "Bitte gib einen Spielernamen oder eine UUID an.", false, null, null, null, null, null);
            return;
        }

        runAsyncAndReplyToDiscord(whitelistApi.removePlayer(name),
                success -> {
                    if (success) {
                        replyPlayerEmbed(e, "Whitelist entfernt", "Spieler wurde erfolgreich von der Whitelist entfernt.", true, name, null,
                                null, null, "Name-basiert");
                    } else {
                        replyPlayerEmbed(e, "Nicht gefunden", "Spieler ist nicht auf der Whitelist.", false, name, null,
                                null, null, "Name-basiert");
                    }
                    logWhitelistAction(e, "remove", name, null, success, "per Name");
                },
                error -> {
                    replySimple(e, "Fehler beim Auflösen des Spielers `" + name + "`.", false, null, null, null, null, "Mojang-API-Fehler");
                    logWhitelistAction(e, "remove", name, null, false, "per Name (Fehler: " + error.getMessage() + ")");
                });
    }

    private void handleAddTemp(@NonNull SlashCommandInteractionEvent e) {
        String name = getRequiredString(e, "name");
        OptionMapping uuidOption = e.getOption("uuid");

        long durationMs = parseDurationMs(e);
        if (durationMs <= 0) {
            replySimple(e, "Die Dauer muss größer als 0 Minuten sein.", false, null, null, null, null, "Dauer ungültig");
            return;
        }

        if (uuidOption != null) {
            UUID uuid = parseUuid(uuidOption.getAsString(), e);
            if (uuid == null) {
                return;
            }
            runOnMainThread(() -> whitelistApi.addPlayerTemp(uuid, name == null ? "" : name, durationMs), success -> {
                if (success) {
                    replyPlayerEmbed(e, "Temporär hinzugefügt", "Spieler wurde temporär zur Whitelist hinzugefügt.", true, name == null ? uuid.toString() : name, uuid,
                            System.currentTimeMillis(), System.currentTimeMillis() + durationMs, formatMinutes(durationMs));
                    logWhitelistAction(e, "addtemp", name, uuid, true, formatMinutes(durationMs));
                } else {
                    replyPlayerEmbed(e, "Temporär nicht hinzugefügt", "Spieler konnte nicht temporär zur Whitelist hinzugefügt werden.", false, name == null ? uuid.toString() : name, uuid,
                            null, null, formatMinutes(durationMs));
                    logWhitelistAction(e, "addtemp", name, uuid, false, formatMinutes(durationMs));
                }
            });
            return;
        }

        if (name == null || name.trim().isEmpty()) {
            replySimple(e, "Bitte gib einen Spielernamen oder eine UUID an.", false, null, null, null, null, null);
            return;
        }

        runAsyncAndReplyToDiscord(UUIDUtil.getOnlineUuidAsync(name), uuid -> {
            runOnMainThread(() -> whitelistApi.addPlayerTemp(uuid, name, durationMs), success -> {
                if (success) {
                    replyPlayerEmbed(e, "Temporär hinzugefügt", "Spieler wurde temporär zur Whitelist hinzugefügt.", true, name, uuid,
                            System.currentTimeMillis(), System.currentTimeMillis() + durationMs, formatMinutes(durationMs));
                    logWhitelistAction(e, "addtemp", name, uuid, true, formatMinutes(durationMs));
                } else {
                    replyPlayerEmbed(e, "Temporär nicht hinzugefügt", "Spieler konnte nicht temporär zur Whitelist hinzugefügt werden.", false, name, uuid,
                            null, null, formatMinutes(durationMs));
                    logWhitelistAction(e, "addtemp", name, uuid, false, formatMinutes(durationMs));
                }
            });
        }, error -> {
            replySimple(e, "Fehler beim Auflösen des Spielers `" + name + "`.", false, null, null, null, null, "Mojang-API-Fehler");
            logWhitelistAction(e, "addtemp", name, null, false, "Fehler: " + error.getMessage());
        });
    }

    private void handleSetTemp(@NonNull SlashCommandInteractionEvent e) {
        String name = getRequiredString(e, "name");
        OptionMapping uuidOption = e.getOption("uuid");

        long durationMs = parseDurationMs(e);
        if (durationMs <= 0) {
            replySimple(e, "Die Dauer muss größer als 0 Minuten sein.", false, null, null, null, null, "Dauer ungültig");
            return;
        }

        if (uuidOption != null) {
            UUID uuid = parseUuid(uuidOption.getAsString(), e);
            if (uuid == null) {
                return;
            }
            runOnMainThread(() -> whitelistApi.setPlayerTemp(uuid, durationMs), success -> {
                if (success) {
                    replyPlayerEmbed(e, "Zeit gesetzt", "Temporäre Whitelist wurde aktualisiert.", true, name == null ? uuid.toString() : name, uuid,
                            System.currentTimeMillis(), System.currentTimeMillis() + durationMs, formatMinutes(durationMs));
                    logWhitelistAction(e, "settemp", name, uuid, true, formatMinutes(durationMs));
                } else {
                    replyPlayerEmbed(e, "Zeit nicht gesetzt", "UUID ist nicht auf der Whitelist oder kein temporärer Eintrag vorhanden.", false, name == null ? uuid.toString() : name, uuid,
                            null, null, formatMinutes(durationMs));
                    logWhitelistAction(e, "settemp", name, uuid, false, formatMinutes(durationMs));
                }
            });
            return;
        }

        if (name == null || name.trim().isEmpty()) {
            replySimple(e, "Bitte gib einen Spielernamen oder eine UUID an.", false, null, null, null, null, null);
            return;
        }

        runAsyncAndReplyToDiscord(UUIDUtil.getOnlineUuidAsync(name), uuid -> {
            runOnMainThread(() -> whitelistApi.setPlayerTemp(uuid, durationMs), success -> {
                if (success) {
                    replyPlayerEmbed(e, "Zeit gesetzt", "Temporäre Whitelist wurde aktualisiert.", true, name, uuid,
                            System.currentTimeMillis(), System.currentTimeMillis() + durationMs, formatMinutes(durationMs));
                    logWhitelistAction(e, "settemp", name, uuid, true, formatMinutes(durationMs));
                } else {
                    replyPlayerEmbed(e, "Zeit nicht gesetzt", "Spieler ist nicht auf der Whitelist oder kein temporärer Eintrag vorhanden.", false, name, uuid,
                            null, null, formatMinutes(durationMs));
                    logWhitelistAction(e, "settemp", name, uuid, false, formatMinutes(durationMs));
                }
            });
        }, error -> {
            replySimple(e, "Fehler beim Auflösen des Spielers `" + name + "`.", false, null, null, null, null, "Mojang-API-Fehler");
            logWhitelistAction(e, "settemp", name, null, false, "Fehler: " + error.getMessage());
        });
    }

    private void handleExtendTemp(@NonNull SlashCommandInteractionEvent e) {
        String name = getRequiredString(e, "name");
        OptionMapping uuidOption = e.getOption("uuid");

        long durationMs = parseDurationMs(e);
        if (durationMs <= 0) {
            replySimple(e, "Die Dauer muss größer als 0 Minuten sein.", false, null, null, null, null, "Dauer ungültig");
            return;
        }

        if (uuidOption != null) {
            UUID uuid = parseUuid(uuidOption.getAsString(), e);
            if (uuid == null) {
                return;
            }
            runOnMainThread(() -> whitelistApi.extendPlayerTemp(uuid, durationMs), success -> {
                if (success) {
                    replyPlayerEmbed(e, "Zeit verlängert", "Temporäre Whitelist wurde verlängert.", true, name == null ? uuid.toString() : name, uuid,
                            System.currentTimeMillis(), System.currentTimeMillis() + durationMs, "+" + formatMinutes(durationMs));
                    logWhitelistAction(e, "extendtemp", name, uuid, true, "+" + formatMinutes(durationMs));
                } else {
                    replyPlayerEmbed(e, "Zeit nicht verlängert", "UUID hat keinen temporären Whitelist-Eintrag oder konnte nicht verlängert werden.", false, name == null ? uuid.toString() : name, uuid,
                            null, null, "+" + formatMinutes(durationMs));
                    logWhitelistAction(e, "extendtemp", name, uuid, false, "+" + formatMinutes(durationMs));
                }
            });
            return;
        }

        if (name == null || name.trim().isEmpty()) {
            replySimple(e, "Bitte gib einen Spielernamen oder eine UUID an.", false, null, null, null, null, null);
            return;
        }

        runAsyncAndReplyToDiscord(UUIDUtil.getOnlineUuidAsync(name), uuid -> {
            runOnMainThread(() -> whitelistApi.extendPlayerTemp(uuid, durationMs), success -> {
                if (success) {
                    replyPlayerEmbed(e, "Zeit verlängert", "Temporäre Whitelist wurde verlängert.", true, name, uuid,
                            System.currentTimeMillis(), System.currentTimeMillis() + durationMs, "+" + formatMinutes(durationMs));
                    logWhitelistAction(e, "extendtemp", name, uuid, true, "+" + formatMinutes(durationMs));
                } else {
                    replyPlayerEmbed(e, "Zeit nicht verlängert", "Spieler hat keinen temporären Whitelist-Eintrag oder konnte nicht verlängert werden.", false, name, uuid,
                            null, null, "+" + formatMinutes(durationMs));
                    logWhitelistAction(e, "extendtemp", name, uuid, false, "+" + formatMinutes(durationMs));
                }
            });
        }, error -> {
            replySimple(e, "Fehler beim Auflösen des Spielers `" + name + "`.", false, null, null, null, null, "Mojang-API-Fehler");
            logWhitelistAction(e, "extendtemp", name, null, false, "Fehler: " + error.getMessage());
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
                    fetchEntryDetailsAndReply(e, uuid, null, true, "Spieler ist derzeit auf der Whitelist.");
                } else {
                    replyPlayerEmbed(e, "Nicht gelistet", "UUID ist derzeit nicht auf der Whitelist.", false, null, uuid,
                            null, null, "Status: disabled");
                }
                logWhitelistAction(e, "check", null, uuid, whitelisted, "UUID status");
            });
            return;
        }

        if (name == null || name.trim().isEmpty()) {
            replySimple(e, "Bitte gib einen Spielernamen oder eine UUID an.", false, null, null, null, null, null);
            return;
        }

        runAsyncAndReplyToDiscord(whitelistApi.isWhitelisted(name),
                whitelisted -> {
                    if (whitelisted) {
                        resolveNameToUuid(name, uuid -> {
                            if (uuid == null) {
                                replySimple(e, "Fehler beim Auflösen des Spielers `" + name + "`.", false, name, null, null, null, "Mojang-API-Fehler");
                                return;
                            }
                            fetchEntryDetailsAndReply(e, uuid, name, true, "Spieler ist derzeit auf der Whitelist.");
                        });
                    } else {
                        replyPlayerEmbed(e, "Nicht gelistet", "Spieler ist derzeit nicht auf der Whitelist.", false, name, null,
                                null, null, "Status: disabled");
                    }
                    logWhitelistAction(e, "check", name, null, whitelisted, "Name status");
                },
                error -> {
                    replySimple(e, "Fehler beim Auflösen des Spielers `" + name + "`.", false, null, null, null, null, "Mojang-API-Fehler");
                    logWhitelistAction(e, "check", name, null, false, "Name status (Fehler: " + error.getMessage() + ")");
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

        String playerText = name != null ? name : (uuid != null ? uuid.toString() : "Unbekannt");
        String actor = e.getUser() != null ? e.getUser().getAsMention() : "System";
        String actionTitle = switch (action) {
            case "add" -> "Whitelist hinzufügen";
            case "remove" -> "Whitelist entfernen";
            case "addtemp" -> "Temporäre Whitelist hinzufügen";
            case "settemp" -> "Temporäre Whitelist setzen";
            case "extendtemp" -> "Temporäre Whitelist verlängern";
            case "check" -> "Whitelist prüfen";
            default -> action;
        };

        MessageEmbed embed = new EmbedBuilder()
                .setTitle(success ? "✅ Whitelist-Log" : "❌ Whitelist-Log")
                .setDescription("**Aktion:** " + actionTitle)
                .setColor(success ? java.awt.Color.GREEN.getRGB() : java.awt.Color.RED.getRGB())
                .addField("Ausgeführt von", actor, false)
                .addField("Spieler", playerText, false)
                .addField("UUID", uuid != null ? uuid.toString() : "Keine UUID verfügbar", false)
                .addField("Ergebnis", success ? "Erfolgreich" : "Fehlgeschlagen", false)
                .addField("Details", details == null || details.isBlank() ? "Keine Details" : details, false)
                .setFooter("mWL-Connect | Log Channel")
                .setTimestamp(java.time.Instant.now())
                .build();

        channel.sendMessageEmbeds(embed).queue(null, failure -> {
        });
    }

    private void replySimple(@NonNull SlashCommandInteractionEvent e, @NonNull String message, boolean success,
                            String displayName, UUID uuid, Long addedAt, Long expiresAt, String details) {
        replyPlayerEmbed(e, success ? "Erfolgreich" : "Fehler", message, success, displayName, uuid, addedAt, expiresAt, details);
    }

    private void replyPlayerEmbed(@NonNull SlashCommandInteractionEvent e, @NonNull String title,
                                 @NonNull String description, boolean success,
                                 String displayName, UUID uuid, Long addedAt, Long expiresAt, String details) {
        EmbedBuilder builder = new EmbedBuilder()
                .setTitle("mWL » " + title)
                .setDescription(description)
                .setColor(success ? new Color(26, 235, 113) : new Color(235, 26, 61))
                .setFooter("mWL-Connect | Whitelist")
                .setTimestamp(Instant.now());

        String playerName = displayName == null || displayName.isBlank() ? (uuid != null ? uuid.toString() : "Unbekannt") : displayName;
        if (uuid != null) {
            builder.setThumbnail("https://mc-heads.net/avatar/" + uuid + "/128");
        }

        builder.addField("Spieler", playerName, false);
        if (uuid != null) {
            builder.addField("UUID", uuid.toString(), false);
        }
        if (addedAt != null) {
            builder.addField("Hinzugefügt am", formatDateTime(addedAt), false);
        }
        if (expiresAt != null) {
            builder.addField("Ablaufzeit", formatExpiryValue(expiresAt), false);
        }
        if (details != null && !details.isBlank()) {
            builder.addField("Details", details, false);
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

            String details = permanent ? "Dauerhaft / enabled" : (expiresAt != null && expiresAt > 0 ? "Temporär / active" : "enabled");
            replyPlayerEmbed(e, whitelisted ? "Whitelist aktiv" : "Nicht gelistet",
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

    private String formatDateTime(long epochMilli) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss").withZone(ZoneId.systemDefault());
        return formatter.format(Instant.ofEpochMilli(epochMilli));
    }

    private String formatExpiryValue(long expiresAt) {
        if (expiresAt <= 0) {
            return "Dauerhaft / unendlich";
        }
        return formatDateTime(expiresAt);
    }

    private String getRequiredString(@NonNull SlashCommandInteractionEvent e, @NonNull String optionName) {
        OptionMapping option = e.getOption(optionName);
        return option == null ? null : option.getAsString();
    }

    private UUID parseUuid(String value, @NonNull SlashCommandInteractionEvent e) {
        if (value == null || value.trim().isEmpty()) {
            replySimple(e, "Bitte gib eine UUID an.", false, null, null, null, null, "UUID fehlt");
            return null;
        }

        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException ex) {
            replySimple(e, "Ungültige UUID: `" + value + "`", false, null, null, null, null, "UUID format invalid");
            return null;
        }
    }

    private long parseDurationMs(@NonNull SlashCommandInteractionEvent e) {
        OptionMapping option = e.getOption("duration");
        if (option == null) {
            return -1L;
        }

        double minutes = option.getAsDouble();
        if (minutes <= 0) {
            return -1L;
        }

        return (long) (minutes * 60_000L);
    }

    private String formatMinutes(long durationMs) {
        return (durationMs / 60_000L) + " Minute(n)";
    }
}
