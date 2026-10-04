package de.knabbiii.mwlconnect.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.knabbiii.mwlconnect.MWLConnect;
import me.truec0der.mwhitelist.api.event.PlayerWhitelistExpiredEvent;
import me.truec0der.mwhitelist.api.event.PlayerWhitelistRemoveEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.entity.Player;
import org.bukkit.Bukkit;
import net.kyori.adventure.text.Component;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Locale;

public class AccountHandler implements Listener {
    private final MWLConnect plugin;
    private final File accountsFile;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public AccountHandler(MWLConnect plugin) {
        this.plugin = plugin;
        this.accountsFile = new File(plugin.getDataFolder(), "accounts.json");
        ensureFile();
    }

    public synchronized void matchAccount(String minecraftUsername, String discordUserId) {
        if (minecraftUsername == null || minecraftUsername.isBlank()
                || discordUserId == null || discordUserId.isBlank()) {
            return;
        }

        JsonObject root = readRoot();
        JsonArray accounts = root.getAsJsonArray("accounts");
        String normalizedName = minecraftUsername.trim().toLowerCase(Locale.ROOT);

        for (JsonElement element : accounts) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject account = element.getAsJsonObject();
            String existingName = getString(account, "minecraftUsername");
            if (existingName != null && existingName.trim().toLowerCase(Locale.ROOT).equals(normalizedName)) {
                account.addProperty("minecraftUsername", minecraftUsername.trim());
                account.addProperty("discordUserId", discordUserId.trim());
                writeRoot(root);
                return;
            }
        }

        JsonObject account = new JsonObject();
        account.addProperty("minecraftUsername", minecraftUsername.trim());
        account.addProperty("discordUserId", discordUserId.trim());
        accounts.add(account);
        writeRoot(root);
    }

    public synchronized String getMinecraftUsername(String discordUserId) {
        if (discordUserId == null || discordUserId.isBlank()) {
            return null;
        }

        JsonObject root = readRoot();
        JsonArray accounts = root.getAsJsonArray("accounts");
        String normalizedId = discordUserId.trim();

        for (JsonElement element : accounts) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject account = element.getAsJsonObject();
            String existingId = getString(account, "discordUserId");
            if (existingId != null && existingId.trim().equals(normalizedId)) {
                return getString(account, "minecraftUsername");
            }
        }
        return null;
    }

    public synchronized String getDiscordUserId(String minecraftUsername) {
        if (minecraftUsername == null || minecraftUsername.isBlank()) {
            return null;
        }

        JsonObject root = readRoot();
        JsonArray accounts = root.getAsJsonArray("accounts");
        String normalizedName = minecraftUsername.trim().toLowerCase(Locale.ROOT);

        for (JsonElement element : accounts) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject account = element.getAsJsonObject();
            String existingName = getString(account, "minecraftUsername");
            if (existingName != null && existingName.trim().toLowerCase(Locale.ROOT).equals(normalizedName)) {
                return getString(account, "discordUserId");
            }
        }
        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWhitelistRemove(PlayerWhitelistRemoveEvent event) {
        removeAccountAndKick(event.getName(), event.getUuid(), "discord.whitelist.kick_removed");
    }

    @EventHandler
    public void onWhitelistExpired(PlayerWhitelistExpiredEvent event) {
        removeAccountAndKick(event.getName(), event.getUuid(), "discord.whitelist.kick_expired");
    }

    public void removeAccountAndKick(String minecraftUsername, java.util.UUID uuid, String messageKey) {
        removeAccount(minecraftUsername);
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = uuid != null
                    ? Bukkit.getPlayer(uuid)
                    : minecraftUsername == null ? null : Bukkit.getPlayerExact(minecraftUsername);
            if (player != null && player.isOnline()) {
                player.kick(Component.text(plugin.getMessages().get(messageKey)));
            }
        });
    }

    public synchronized void removeAccount(String minecraftUsername) {
        if (minecraftUsername == null || minecraftUsername.isBlank()) {
            return;
        }

        JsonObject root = readRoot();
        JsonArray accounts = root.getAsJsonArray("accounts");
        String normalizedName = minecraftUsername.trim().toLowerCase(Locale.ROOT);
        boolean changed = false;

        for (int index = accounts.size() - 1; index >= 0; index--) {
            JsonElement element = accounts.get(index);
            if (!element.isJsonObject()) {
                continue;
            }
            String existingName = getString(element.getAsJsonObject(), "minecraftUsername");
            if (existingName != null && existingName.trim().toLowerCase(Locale.ROOT).equals(normalizedName)) {
                accounts.remove(index);
                changed = true;
            }
        }

        if (changed) {
            writeRoot(root);
        }
    }

    private void ensureFile() {
        if (accountsFile.exists()) {
            return;
        }

        File parent = accountsFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IllegalStateException("Could not create plugin data directory: " + parent);
        }

        JsonObject root = new JsonObject();
        root.add("accounts", new JsonArray());
        writeRoot(root);
    }

    private JsonObject readRoot() {
        try (FileReader reader = new FileReader(accountsFile)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonObject()) {
                throw new IOException("Root element is not an object");
            }
            JsonObject root = parsed.getAsJsonObject();
            if (!root.has("accounts") || !root.get("accounts").isJsonArray()) {
                root.add("accounts", new JsonArray());
            }
            return root;
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException("Could not read " + accountsFile.getName(), exception);
        }
    }

    private void writeRoot(JsonObject root) {
        try (FileWriter writer = new FileWriter(accountsFile)) {
            gson.toJson(root, writer);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not write " + accountsFile.getName(), exception);
        }
    }

    private String getString(JsonObject object, String property) {
        JsonElement value = object.get(property);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }
}
