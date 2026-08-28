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

    public String get(String path, String placeholder, String value) {
        return get(path).replace("{" + placeholder + "}", value);
    }
}
