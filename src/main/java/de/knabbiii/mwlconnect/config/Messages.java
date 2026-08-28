package de.knabbiii.mwlconnect.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public class Messages {

    private final FileConfiguration messages;

    public Messages(JavaPlugin plugin) {
        plugin.saveResource("messages.yml", false);
        this.messages = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "messages.yml"));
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
