package de.knabbiii.mwlconnect.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class Messages {

    private final FileConfiguration messages;

    public Messages(JavaPlugin plugin) {
        plugin.saveResource("messages.yml", false);

        File file = new File(plugin.getDataFolder(), "messages.yml");
        this.messages = YamlConfiguration.loadConfiguration(file);

        if (mergeMissingDefaults(plugin, file)) {
            try {
                this.messages.save(file);
            } catch (IOException e) {
                plugin.getLogger().warning("Could not save merged messages.yml: " + e.getMessage());
            }
        }
    }

    /**
     * Older installs keep whatever messages.yml they already have on disk (saveResource never
     * overwrites it), so keys added by later plugin versions would otherwise silently be missing.
     * Copies over only the keys the on-disk file doesn't already have.
     */
    private boolean mergeMissingDefaults(JavaPlugin plugin, File file) {
        try (InputStream resource = plugin.getResource("messages.yml")) {
            if (resource == null) {
                return false;
            }

            FileConfiguration defaults = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(resource, StandardCharsets.UTF_8));

            boolean changed = false;
            for (String key : defaults.getKeys(true)) {
                if (defaults.isConfigurationSection(key)) {
                    continue;
                }
                if (!messages.isSet(key)) {
                    messages.set(key, defaults.get(key));
                    changed = true;
                }
            }
            return changed;
        } catch (IOException e) {
            plugin.getLogger().warning("Could not read bundled messages.yml: " + e.getMessage());
            return false;
        }
    }

    public String get(String path) {
        return messages.getString(path, path);
    }

    public String get(String path, String... placeholders) {
        String message = get(path);
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            message = message.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
        }
        return message;
    }
}
