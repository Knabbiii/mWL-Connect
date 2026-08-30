package de.knabbiii.mwlconnect.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Messages {

    private static final Pattern LANGUAGE_FILE = Pattern.compile("lang_([A-Za-z0-9_-]+)\\.yml");
    private final JavaPlugin plugin;
    private FileConfiguration messages;

    public Messages(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        saveLanguageResource("en");
        saveLanguageResource("de");

        String language = plugin.getConfig().getString("discord.language", plugin.getConfig().getString("language", "en"));
        if (language == null || language.isBlank()) {
            language = "en";
        }
        final String requestedLanguage = language;
        List<String> availableLanguages = getAvailableLanguages();
        String locale = availableLanguages.stream()
                .filter(value -> value.equalsIgnoreCase(requestedLanguage))
                .findFirst()
                .orElseGet(() -> availableLanguages.stream()
                        .filter(value -> value.equalsIgnoreCase("en"))
                        .findFirst()
                        .orElse(availableLanguages.get(0)));

        File file = new File(plugin.getDataFolder(), "lang" + File.separator + "lang_" + locale + ".yml");
        if (!file.exists() || file.length() == 0L) {
            saveLanguageResource(locale);
        }

        this.messages = YamlConfiguration.loadConfiguration(file);

        if (mergeMissingDefaults(locale, file)) {
            try {
                this.messages.save(file);
            } catch (IOException e) {
                plugin.getLogger().warning("Could not save merged lang_" + locale + ".yml: " + e.getMessage());
            }
        }
    }

    public String getCurrentLanguage() {
        String language = plugin.getConfig().getString("discord.language", plugin.getConfig().getString("language", "en"));
        if (language == null || language.isBlank()) {
            return getAvailableLanguages().get(0);
        }
        return getAvailableLanguages().stream()
                .filter(value -> value.equalsIgnoreCase(language))
                .findFirst()
                .orElse(getAvailableLanguages().get(0));
    }

    public List<String> getAvailableLanguages() {
        saveLanguageResource("en");
        saveLanguageResource("de");

        File directory = new File(plugin.getDataFolder(), "lang");
        File[] files = directory.listFiles((dir, name) -> LANGUAGE_FILE.matcher(name).matches());
        List<String> languages = new ArrayList<>();
        if (files != null) {
            for (File file : files) {
                Matcher matcher = LANGUAGE_FILE.matcher(file.getName());
                if (matcher.matches()) {
                    languages.add(matcher.group(1));
                }
            }
        }
        languages.sort(Comparator.comparing(String::toLowerCase));
        return languages;
    }

    private void saveLanguageResource(String locale) {
        String resourceName = "lang/lang_" + locale + ".yml";
        if (plugin.getResource(resourceName) == null) {
            return;
        }
        File file = new File(plugin.getDataFolder(), resourceName.replace('/', File.separatorChar));
        if (!file.exists() || file.length() == 0L) {
            file.getParentFile().mkdirs();
            plugin.saveResource(resourceName, false);
        }
    }

    private boolean mergeMissingDefaults(String locale, File file) {
        String resourceName = "lang/lang_" + locale + ".yml";
        try (InputStream resource = plugin.getResource(resourceName)) {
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
            plugin.getLogger().warning("Could not read bundled " + resourceName + ": " + e.getMessage());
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
