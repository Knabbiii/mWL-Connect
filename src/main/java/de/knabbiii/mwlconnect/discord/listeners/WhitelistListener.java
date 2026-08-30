package de.knabbiii.mwlconnect.discord.listeners;

import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import org.bukkit.Bukkit;
import org.jspecify.annotations.NonNull;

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
            e.getHook().editOriginal("Bitte gib einen Spielername an.").queue();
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
                    e.getHook().editOriginal("Spieler `" + name + "` wurde dauerhaft zur Whitelist hinzugefügt.").queue();
                    logWhitelistAction(e, "add", name, uuid, true, "dauerhaft");
                } else {
                    e.getHook().editOriginal("Spieler `" + name + "` konnte nicht zur Whitelist hinzugefügt werden.").queue();
                    logWhitelistAction(e, "add", name, uuid, false, "dauerhaft");
                }
            });
            return;
        }

        CompletableFuture<Boolean> addFuture = whitelistApi.addPlayer(name);
        runAsyncAndReplyToDiscord(addFuture,
                success -> {
                    e.getHook().editOriginal(success
                                    ? "Spieler `" + name + "` wurde per Name zur Whitelist hinzugefügt."
                                    : "Spieler `" + name + "` konnte nicht zur Whitelist hinzugefügt werden.")
                            .queue();
                    logWhitelistAction(e, "add", name, null, success, "per Name");
                },
                error -> {
                    e.getHook().editOriginal("Fehler beim Auflösen des Spielers `" + name + "`. ").queue();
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
                    e.getHook().editOriginal("UUID `" + uuid + "` wurde von der Whitelist entfernt.").queue();
                } else {
                    e.getHook().editOriginal("UUID `" + uuid + "` ist nicht auf der Whitelist.").queue();
                }
            });
            return;
        }

        if (name == null || name.trim().isEmpty()) {
            e.getHook().editOriginal("Bitte gib einen Spielernamen oder eine UUID an.").queue();
            return;
        }

        runAsyncAndReplyToDiscord(whitelistApi.removePlayer(name),
                success -> {
                    e.getHook().editOriginal(success
                                    ? "Spieler `" + name + "` wurde von der Whitelist entfernt."
                                    : "Spieler `" + name + "` ist nicht auf der Whitelist.")
                            .queue();
                    logWhitelistAction(e, "remove", name, null, success, "per Name");
                },
                error -> {
                    e.getHook().editOriginal("Fehler beim Auflösen des Spielers `" + name + "`. ").queue();
                    logWhitelistAction(e, "remove", name, null, false, "per Name (Fehler: " + error.getMessage() + ")");
                });
    }

    private void handleAddTemp(@NonNull SlashCommandInteractionEvent e) {
        UUID uuid = parseUuid(getRequiredString(e, "uuid"), e);
        if (uuid == null) {
            return;
        }

        String name = getRequiredString(e, "name");
        if (name == null) {
            e.getHook().editOriginal("Bitte gib einen Spielername an.").queue();
            return;
        }

        long durationMs = parseDurationMs(e);
        if (durationMs <= 0) {
            e.getHook().editOriginal("Die Dauer muss größer als 0 Minuten sein.").queue();
            return;
        }

        runOnMainThread(() -> whitelistApi.addPlayerTemp(uuid, name, durationMs), success -> {
            if (success) {
                e.getHook().editOriginal("Spieler `" + name + "` wurde für " + formatMinutes(durationMs) + " zur Whitelist hinzugefügt.").queue();
                logWhitelistAction(e, "addtemp", name, uuid, true, formatMinutes(durationMs));
            } else {
                e.getHook().editOriginal("Spieler `" + name + "` konnte nicht temporär zur Whitelist hinzugefügt werden.").queue();
                logWhitelistAction(e, "addtemp", name, uuid, false, formatMinutes(durationMs));
            }
        });
    }

    private void handleSetTemp(@NonNull SlashCommandInteractionEvent e) {
        UUID uuid = parseUuid(getRequiredString(e, "uuid"), e);
        if (uuid == null) {
            return;
        }

        long durationMs = parseDurationMs(e);
        if (durationMs <= 0) {
            e.getHook().editOriginal("Die Dauer muss größer als 0 Minuten sein.").queue();
            return;
        }

        runOnMainThread(() -> whitelistApi.setPlayerTemp(uuid, durationMs), success -> {
            if (success) {
                e.getHook().editOriginal("Die temporäre Whitelist für UUID `" + uuid + "` wurde auf " + formatMinutes(durationMs) + " gesetzt.").queue();
                logWhitelistAction(e, "settemp", null, uuid, true, formatMinutes(durationMs));
            } else {
                e.getHook().editOriginal("UUID `" + uuid + "` ist nicht auf der Whitelist oder kein temporärer Eintrag vorhanden.").queue();
                logWhitelistAction(e, "settemp", null, uuid, false, formatMinutes(durationMs));
            }
        });
    }

    private void handleExtendTemp(@NonNull SlashCommandInteractionEvent e) {
        UUID uuid = parseUuid(getRequiredString(e, "uuid"), e);
        if (uuid == null) {
            return;
        }

        long durationMs = parseDurationMs(e);
        if (durationMs <= 0) {
            e.getHook().editOriginal("Die Dauer muss größer als 0 Minuten sein.").queue();
            return;
        }

        runOnMainThread(() -> whitelistApi.extendPlayerTemp(uuid, durationMs), success -> {
            if (success) {
                e.getHook().editOriginal("Die temporäre Whitelist für UUID `" + uuid + "` wurde um " + formatMinutes(durationMs) + " verlängert.").queue();
                logWhitelistAction(e, "extendtemp", null, uuid, true, "+" + formatMinutes(durationMs));
            } else {
                e.getHook().editOriginal("UUID `" + uuid + "` hat keinen temporären Whitelist-Eintrag oder konnte nicht verlängert werden.").queue();
                logWhitelistAction(e, "extendtemp", null, uuid, false, "+" + formatMinutes(durationMs));
            }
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
                    e.getHook().editOriginal("UUID `" + uuid + "` ist derzeit auf der Whitelist.").queue();
                } else {
                    e.getHook().editOriginal("UUID `" + uuid + "` ist derzeit nicht auf der Whitelist.").queue();
                }
                    logWhitelistAction(e, "check", null, uuid, whitelisted, "UUID status");
                });
                return;
            }

            if (name == null || name.trim().isEmpty()) {
                e.getHook().editOriginal("Bitte gib einen Spielernamen oder eine UUID an.").queue();
                return;
            }

            runAsyncAndReplyToDiscord(whitelistApi.isWhitelisted(name),
                    whitelisted -> {
                        e.getHook().editOriginal(whitelisted
                                        ? "Spieler `" + name + "` ist derzeit auf der Whitelist."
                                        : "Spieler `" + name + "` ist derzeit nicht auf der Whitelist.")
                                .queue();
                        logWhitelistAction(e, "check", name, null, whitelisted, "Name status");
                    },
                    error -> {
                        e.getHook().editOriginal("Fehler beim Auflösen des Spielers `" + name + "`. ").queue();
                        logWhitelistAction(e, "check", name, null, false, "Name status (Fehler: " + error.getMessage() + ")");
                    });
    }

    private void runOnMainThread(java.util.function.Supplier<Boolean> action, java.util.function.Consumer<Boolean> onResult) {
        Bukkit.getScheduler().runTask(MWLConnect.getPlugin(MWLConnect.class), () -> {
            boolean result = action.get();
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
        String actor = e.getUser() != null ? e.getUser().getName() : "System";
        String status = success ? "ERFOLGREICH" : "FEHLER";

        channel.sendMessage("[Whitelist] " + actor + " -> " + action + " | Spieler: " + playerText + " | Status: " + status + " | Details: " + details)
                .queue(null, failure -> {
                });
    }

    private String getRequiredString(@NonNull SlashCommandInteractionEvent e, @NonNull String optionName) {
        OptionMapping option = e.getOption(optionName);
        return option == null ? null : option.getAsString();
    }

    private UUID parseUuid(String value, @NonNull SlashCommandInteractionEvent e) {
        if (value == null || value.trim().isEmpty()) {
            e.getHook().editOriginal("Bitte gib eine UUID an.").queue();
            return null;
        }

        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException ex) {
            e.getHook().editOriginal("Ungültige UUID: `" + value + "`").queue();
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
