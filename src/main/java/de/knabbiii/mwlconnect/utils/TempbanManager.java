package de.knabbiii.mwlconnect.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import de.knabbiii.mwlconnect.discord.listeners.SetupListener;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import me.truec0der.mwhitelist.api.WhitelistEntry;
import me.truec0der.mwhitelist.util.UUIDUtil;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.exceptions.HierarchyException;
import org.bukkit.Bukkit;

import java.awt.Color;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class TempbanManager {

    private final MWLConnect plugin;
    private final Messages messages;
    private final AccountHandler accountHandler;
    private final WhitelistAPI whitelistApi;
    private final File tempbansFile;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public TempbanManager(MWLConnect plugin, Messages messages, AccountHandler accountHandler, WhitelistAPI whitelistApi) {
        this.plugin = plugin;
        this.messages = messages;
        this.accountHandler = accountHandler;
        this.whitelistApi = whitelistApi;
        this.tempbansFile = new File(plugin.getDataFolder(), "tempbans.json");
        ensureFile();
    }

    public synchronized JsonObject getBanEntry(String discordUserId) {
        if (discordUserId == null || discordUserId.isBlank()) {
            return null;
        }
        JsonObject root = readRoot();
        JsonArray bans = root.getAsJsonArray("tempbans");
        for (JsonElement element : bans) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject ban = element.getAsJsonObject();
            if (ban.has("discordUserId") && ban.get("discordUserId").getAsString().equals(discordUserId.trim())) {
                return ban;
            }
        }
        return null;
    }

    public synchronized boolean isBanned(String discordUserId) {
        JsonObject entry = getBanEntry(discordUserId);
        if (entry == null) {
            return false;
        }
        long expiresAt = entry.has("expiresAt") ? entry.get("expiresAt").getAsLong() : 0L;
        return expiresAt > System.currentTimeMillis();
    }

    public CompletableFuture<BanResult> issueTempban(Guild guild, User actor, String discordUserId, String minecraftNameInput, long durationMs, String reason) {
        CompletableFuture<BanResult> future = new CompletableFuture<>();

        String resolvedMcName = minecraftNameInput != null && !minecraftNameInput.isBlank()
                ? minecraftNameInput.trim()
                : (discordUserId != null ? accountHandler.getMinecraftUsername(discordUserId) : null);

        String resolvedDiscordId = discordUserId != null && !discordUserId.isBlank()
                ? discordUserId.trim()
                : (resolvedMcName != null ? accountHandler.getDiscordUserId(resolvedMcName) : null);

        if (resolvedDiscordId == null && resolvedMcName == null) {
            future.complete(new BanResult(false, messages.get("discord.tempban.target_required"), null, null));
            return future;
        }

        String targetDisplay = resolvedMcName != null ? resolvedMcName : "<@" + resolvedDiscordId + ">";
        String roleId = new SetupListener(messages).getChannelId(guild.getId(), "TempbanRole");

        // 1. Assign Discord Tempban role if member and role exist
        if (resolvedDiscordId != null && roleId != null && !roleId.isBlank()) {
            Role role = guild.getRoleById(roleId);
            if (role != null) {
                if (!guild.getSelfMember().canInteract(role)) {
                    future.complete(new BanResult(false, messages.get("discord.tempban.hierarchy_error"), targetDisplay, null));
                    return future;
                }
                guild.retrieveMemberById(resolvedDiscordId).queue(
                        member -> {
                            try {
                                guild.addRoleToMember(member, role).queue(null, error -> {
                                    plugin.getLogger().warning("Could not add tempban role to member " + member.getId() + ": " + error.getMessage());
                                });
                            } catch (HierarchyException ex) {
                                plugin.getLogger().warning("HierarchyException while adding tempban role: " + ex.getMessage());
                            }
                        },
                        failure -> {
                            // Target might not be in guild, proceed with whitelist deduction and tracking
                        }
                );
            }
        }

        // 2. Perform whitelist deduction on Bukkit thread
        long bannedAt = System.currentTimeMillis();
        long expiresAt = bannedAt + durationMs;

        if (resolvedMcName != null) {
            UUIDUtil.getOnlineUuidAsync(resolvedMcName).whenComplete((uuid, error) -> {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    String whitelistImpact = processWhitelistDeduction(resolvedMcName, uuid, durationMs);

                    saveBanRecord(guild.getId(), resolvedDiscordId, resolvedMcName, uuid, bannedAt, expiresAt, durationMs, reason, actor != null ? actor.getId() : null);

                    logTempbanAction(guild, actor, resolvedDiscordId, resolvedMcName, uuid, durationMs, expiresAt, reason, whitelistImpact, true);

                    String msg = switch (whitelistImpact) {
                        case "deducted" -> messages.get("discord.tempban.success_deducted", "target", targetDisplay, "duration", formatMinutes(durationMs), "deducted", formatMinutes(durationMs));
                        case "expired" -> messages.get("discord.tempban.success_expired", "target", targetDisplay, "duration", formatMinutes(durationMs));
                        default -> messages.get("discord.tempban.success", "target", targetDisplay, "duration", formatMinutes(durationMs));
                    };

                    future.complete(new BanResult(true, msg, targetDisplay, whitelistImpact));
                });
            });
        } else {
            saveBanRecord(guild.getId(), resolvedDiscordId, null, null, bannedAt, expiresAt, durationMs, reason, actor != null ? actor.getId() : null);
            logTempbanAction(guild, actor, resolvedDiscordId, null, null, durationMs, expiresAt, reason, "none", true);
            future.complete(new BanResult(true, messages.get("discord.tempban.success", "target", targetDisplay, "duration", formatMinutes(durationMs)), targetDisplay, "none"));
        }

        return future;
    }

    private String processWhitelistDeduction(String minecraftName, UUID uuid, long durationMs) {
        if (whitelistApi == null) {
            return "none";
        }

        WhitelistEntry entry = null;
        if (uuid != null) {
            entry = whitelistApi.getEntry(uuid).orElse(null);
        }
        if (entry == null && minecraftName != null) {
            for (WhitelistEntry e : whitelistApi.getAll()) {
                if (e.getName() != null && e.getName().equalsIgnoreCase(minecraftName)) {
                    entry = e;
                    break;
                }
            }
        }

        if (entry == null || entry.isPermanent() || entry.getExpiresAt() <= 0) {
            return "none";
        }

        long currentExpiresAt = entry.getExpiresAt();
        long now = System.currentTimeMillis();
        long remainingMs = currentExpiresAt - now;

        if (remainingMs <= 0) {
            return "none";
        }

        if (durationMs >= remainingMs) {
            // Ban duration exceeds or equals remaining whitelist time -> safely expire entry
            if (entry.getUuid() != null) {
                whitelistApi.removePlayer(entry.getUuid());
            } else {
                whitelistApi.removePlayer(entry.getName());
            }
            accountHandler.removeAccountAndKick(entry.getName(), entry.getUuid(), "discord.whitelist.kick_expired");
            return "expired";
        } else {
            // Deduct ban duration from active temp whitelist
            long newRemainingMs = remainingMs - durationMs;
            if (entry.getUuid() != null) {
                whitelistApi.setPlayerTemp(entry.getUuid(), newRemainingMs);
            }
            return "deducted";
        }
    }

    public CompletableFuture<Boolean> unban(Guild guild, User actor, String discordUserId, String minecraftNameInput, String reason) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();

        String resolvedMcName = minecraftNameInput != null && !minecraftNameInput.isBlank()
                ? minecraftNameInput.trim()
                : (discordUserId != null ? accountHandler.getMinecraftUsername(discordUserId) : null);

        String resolvedDiscordId = discordUserId != null && !discordUserId.isBlank()
                ? discordUserId.trim()
                : (resolvedMcName != null ? accountHandler.getDiscordUserId(resolvedMcName) : null);

        boolean removed = removeBanRecord(resolvedDiscordId, resolvedMcName);
        if (!removed) {
            future.complete(false);
            return future;
        }

        // Remove Discord role if set
        if (guild != null && resolvedDiscordId != null) {
            String roleId = new SetupListener(messages).getChannelId(guild.getId(), "TempbanRole");
            if (roleId != null && !roleId.isBlank()) {
                Role role = guild.getRoleById(roleId);
                if (role != null) {
                    guild.retrieveMemberById(resolvedDiscordId).queue(
                            member -> {
                                try {
                                    guild.removeRoleFromMember(member, role).queue(null, ignored -> {});
                                } catch (HierarchyException ignored) {
                                }
                            },
                            ignored -> {}
                    );
                }
            }
        }

        if (guild != null) {
            logUnbanAction(guild, actor, resolvedDiscordId, resolvedMcName, reason);
        }

        future.complete(true);
        return future;
    }

    public synchronized void cleanupExpiredTempbans(JDA jda) {
        JsonObject root = readRoot();
        JsonArray bans = root.getAsJsonArray("tempbans");
        long now = System.currentTimeMillis();
        boolean modified = false;

        List<JsonObject> expiredBans = new ArrayList<>();

        for (int i = bans.size() - 1; i >= 0; i--) {
            JsonElement element = bans.get(i);
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject ban = element.getAsJsonObject();
            long expiresAt = ban.has("expiresAt") ? ban.get("expiresAt").getAsLong() : 0L;
            if (expiresAt <= now) {
                expiredBans.add(ban);
                bans.remove(i);
                modified = true;
            }
        }

        if (modified) {
            writeRoot(root);
        }

        for (JsonObject ban : expiredBans) {
            String guildId = ban.has("guildId") ? ban.get("guildId").getAsString() : null;
            String discordUserId = ban.has("discordUserId") ? ban.get("discordUserId").getAsString() : null;
            String mcName = ban.has("minecraftName") ? ban.get("minecraftName").getAsString() : null;

            if (jda != null && guildId != null && discordUserId != null) {
                Guild guild = jda.getGuildById(guildId);
                if (guild != null) {
                    String roleId = new SetupListener(messages).getChannelId(guildId, "TempbanRole");
                    if (roleId != null && !roleId.isBlank()) {
                        Role role = guild.getRoleById(roleId);
                        if (role != null) {
                            guild.retrieveMemberById(discordUserId).queue(
                                    member -> {
                                        try {
                                            guild.removeRoleFromMember(member, role).queue(null, ignored -> {});
                                        } catch (HierarchyException ignored) {
                                        }
                                    },
                                    ignored -> {}
                            );
                        }
                    }
                    logUnbanAction(guild, null, discordUserId, mcName, "Tempban expired");
                }
            }
        }
    }

    private synchronized void saveBanRecord(String guildId, String discordUserId, String minecraftName, UUID uuid, long bannedAt, long expiresAt, long durationMs, String reason, String actorId) {
        JsonObject root = readRoot();
        JsonArray bans = root.getAsJsonArray("tempbans");

        // Remove existing record if present
        for (int i = bans.size() - 1; i >= 0; i--) {
            JsonElement element = bans.get(i);
            if (element.isJsonObject()) {
                JsonObject obj = element.getAsJsonObject();
                if ((discordUserId != null && obj.has("discordUserId") && obj.get("discordUserId").getAsString().equals(discordUserId))
                        || (minecraftName != null && obj.has("minecraftName") && obj.get("minecraftName").getAsString().equalsIgnoreCase(minecraftName))) {
                    bans.remove(i);
                }
            }
        }

        JsonObject record = new JsonObject();
        if (guildId != null) record.addProperty("guildId", guildId);
        if (discordUserId != null) record.addProperty("discordUserId", discordUserId);
        if (minecraftName != null) record.addProperty("minecraftName", minecraftName);
        if (uuid != null) record.addProperty("uuid", uuid.toString());
        record.addProperty("bannedAt", bannedAt);
        record.addProperty("expiresAt", expiresAt);
        record.addProperty("durationMs", durationMs);
        if (reason != null && !reason.isBlank()) record.addProperty("reason", reason);
        if (actorId != null) record.addProperty("actorId", actorId);

        bans.add(record);
        writeRoot(root);
    }

    private synchronized boolean removeBanRecord(String discordUserId, String minecraftName) {
        JsonObject root = readRoot();
        JsonArray bans = root.getAsJsonArray("tempbans");
        boolean removed = false;

        for (int i = bans.size() - 1; i >= 0; i--) {
            JsonElement element = bans.get(i);
            if (element.isJsonObject()) {
                JsonObject obj = element.getAsJsonObject();
                if ((discordUserId != null && obj.has("discordUserId") && obj.get("discordUserId").getAsString().equals(discordUserId))
                        || (minecraftName != null && obj.has("minecraftName") && obj.get("minecraftName").getAsString().equalsIgnoreCase(minecraftName))) {
                    bans.remove(i);
                    removed = true;
                }
            }
        }

        if (removed) {
            writeRoot(root);
        }
        return removed;
    }

    private void logTempbanAction(Guild guild, User actor, String discordUserId, String mcName, UUID uuid, long durationMs, long expiresAt, String reason, String whitelistImpact, boolean success) {
        if (guild == null) return;
        String logChannelId = new SetupListener(messages).getChannelId(guild.getId(), "LogChannel");
        if (logChannelId == null || logChannelId.isBlank()) return;
        TextChannel channel = guild.getTextChannelById(logChannelId);
        if (channel == null) return;

        String targetText = (mcName != null ? mcName : "") + (discordUserId != null ? " (<@" + discordUserId + ">)" : "");
        String actorText = actor != null ? actor.getAsMention() : messages.get("discord.whitelist.generic.actor_unknown");
        String reasonText = reason != null && !reason.isBlank() ? reason : messages.get("discord.tempban.log.reason_none");

        String impactText = switch (whitelistImpact) {
            case "deducted" -> messages.get("discord.tempban.log.whitelist_deducted", "duration", formatMinutes(durationMs));
            case "expired" -> messages.get("discord.tempban.log.whitelist_expired");
            default -> messages.get("discord.tempban.log.whitelist_none");
        };

        EmbedBuilder embed = new EmbedBuilder()
                .setTitle(messages.get("discord.tempban.log.title_ban"))
                .setColor(new Color(235, 26, 61))
                .addField(messages.get("discord.tempban.log.target"), targetText, true)
                .addField(messages.get("discord.tempban.log.actor"), actorText, true)
                .addField(messages.get("discord.tempban.log.duration"), formatMinutes(durationMs), true)
                .addField(messages.get("discord.tempban.log.expiry"), DurationParser.formatDiscordTimestamp(expiresAt), false)
                .addField(messages.get("discord.tempban.log.whitelist_impact"), impactText, false);

        if (reason != null && !reason.isBlank()) {
            embed.addField(messages.get("discord.tempban.log.reason"), reasonText, false);
        }

        if (mcName != null) {
            embed.setThumbnail("https://mc-heads.net/avatar/" + mcName + "/128");
        }

        embed.setFooter(messages.get("discord.whitelist.log.footer"))
                .setTimestamp(Instant.now());

        channel.sendMessageEmbeds(embed.build()).queue(null, ignored -> {});
    }

    private void logUnbanAction(Guild guild, User actor, String discordUserId, String mcName, String reason) {
        if (guild == null) return;
        String logChannelId = new SetupListener(messages).getChannelId(guild.getId(), "LogChannel");
        if (logChannelId == null || logChannelId.isBlank()) return;
        TextChannel channel = guild.getTextChannelById(logChannelId);
        if (channel == null) return;

        String targetText = (mcName != null ? mcName : "") + (discordUserId != null ? " (<@" + discordUserId + ">)" : "");
        String actorText = actor != null ? actor.getAsMention() : messages.get("discord.whitelist.generic.actor_unknown");

        EmbedBuilder embed = new EmbedBuilder()
                .setTitle(messages.get("discord.tempban.log.title_unban"))
                .setColor(new Color(26, 235, 113))
                .addField(messages.get("discord.tempban.log.target"), targetText, true)
                .addField(messages.get("discord.tempban.log.actor"), actorText, true);

        if (reason != null && !reason.isBlank()) {
            embed.addField(messages.get("discord.tempban.log.reason"), reason, false);
        }

        if (mcName != null) {
            embed.setThumbnail("https://mc-heads.net/avatar/" + mcName + "/128");
        }

        embed.setFooter(messages.get("discord.whitelist.log.footer"))
                .setTimestamp(Instant.now());

        channel.sendMessageEmbeds(embed.build()).queue(null, ignored -> {});
    }

    private void ensureFile() {
        if (tempbansFile.exists()) return;
        File parent = tempbansFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IllegalStateException("Could not create plugin data directory: " + parent);
        }
        JsonObject root = new JsonObject();
        root.add("tempbans", new JsonArray());
        writeRoot(root);
    }

    private JsonObject readRoot() {
        try (FileReader reader = new FileReader(tempbansFile)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonObject()) {
                throw new IOException("Root element is not an object");
            }
            JsonObject root = parsed.getAsJsonObject();
            if (!root.has("tempbans") || !root.get("tempbans").isJsonArray()) {
                root.add("tempbans", new JsonArray());
            }
            return root;
        } catch (IOException | RuntimeException e) {
            JsonObject root = new JsonObject();
            root.add("tempbans", new JsonArray());
            return root;
        }
    }

    private void writeRoot(JsonObject root) {
        try (FileWriter writer = new FileWriter(tempbansFile)) {
            gson.toJson(root, writer);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not write " + tempbansFile.getName() + ": " + e.getMessage());
        }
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

    public record BanResult(boolean success, String message, String targetDisplay, String whitelistImpact) {}
}
