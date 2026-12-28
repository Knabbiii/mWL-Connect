package de.knabbiii.mwlconnect;

import de.knabbiii.mwlconnect.config.Messages;
import de.knabbiii.mwlconnect.config.RestApiConfig;
import de.knabbiii.mwlconnect.discord.main.DCBot;
import de.knabbiii.mwlconnect.rest.RestApiServer;
import de.knabbiii.mwlconnect.utils.AccountHandler;
import de.knabbiii.mwlconnect.utils.TempbanManager;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import me.truec0der.mwhitelist.api.WhitelistEntry;
import net.kyori.adventure.text.Component;
import org.bstats.bukkit.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.ArrayList;

public class MWLConnect extends JavaPlugin {

    private static final String DEFAULT_TOKEN = "GENERATED_ON_FIRST_START";
    // Plugin ID from https://bstats.org/what-is-my-plugin-id (metrics stay off while <= 0)
    private static final int BSTATS_PLUGIN_ID = 36346;

    private WhitelistAPI whitelistApi;
    private RestApiServer restApiServer;
    private Messages messages;
    private DCBot bot;
    private AccountHandler accountHandler;
    private TempbanManager tempbanManager;
    private FileConfiguration minecraftConfig;
    private FileConfiguration discordConfig;
    private BukkitTask whitelistExpiryTask;
    private BukkitTask tempbanExpiryTask;


    @Override
    public void onEnable() {
        loadConfigs();

        messages = new Messages(this);

        RegisteredServiceProvider<WhitelistAPI> provider =
                Bukkit.getServicesManager().getRegistration(WhitelistAPI.class);

        if (provider == null) {
            getLogger().severe(messages.get("plugin-not-found"));
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        whitelistApi = provider.getProvider();
        accountHandler = new AccountHandler(this);
        Bukkit.getPluginManager().registerEvents(accountHandler, this);
        tempbanManager = new TempbanManager(this, messages, accountHandler, whitelistApi);

        whitelistExpiryTask = Bukkit.getScheduler().runTaskTimer(this, this::cleanupExpiredWhitelistEntries, 20L, 20L);
        tempbanExpiryTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (bot != null && bot.getJda() != null) {
                tempbanManager.cleanupExpiredTempbans(bot.getJda());
            }
        }, 20L, 20L);

        bot = new DCBot(messages, whitelistApi);

        messages.reload();
        ensureRestApiToken();
        initDiscordBot();

        RestApiConfig restApiConfig = new RestApiConfig(minecraftConfig);
        if (restApiConfig.isEnabled()) {
            restApiServer = new RestApiServer(this, whitelistApi, restApiConfig, messages);
            restApiServer.start();
        }

        if (BSTATS_PLUGIN_ID > 0 && minecraftConfig.getBoolean("metrics.enabled", true)) {
            new Metrics(this, BSTATS_PLUGIN_ID);
        }
    }

    @Override
    public void onDisable() {
        if (whitelistExpiryTask != null) {
            whitelistExpiryTask.cancel();
        }
        if (tempbanExpiryTask != null) {
            tempbanExpiryTask.cancel();
        }
        if (bot != null) {
            bot.shutdownBot();
        }
        if (restApiServer != null) {
            restApiServer.stop();
        }
    }

    public WhitelistAPI getWhitelistApi() {
        return whitelistApi;
    }

    public AccountHandler getAccountHandler() {
        return accountHandler;
    }

    public TempbanManager getTempbanManager() {
        return tempbanManager;
    }

    public Messages getMessages() {
        return messages;
    }

    public FileConfiguration getMinecraftConfig() {
        return minecraftConfig;
    }

    public FileConfiguration getDiscordConfig() {
        return discordConfig;
    }

    public void saveMinecraftConfig() {
        saveConfigFile("config.yml", minecraftConfig);
    }

    public void saveDiscordConfig() {
        saveConfigFile("discord.yml", discordConfig);
    }

    private void initDiscordBot() {
        bot.initDCBot(discordConfig.getString("token"), discordConfig.getString("guildID"));
    }

    private void ensureRestApiToken() {
        String token = minecraftConfig.getString("rest-api.token", DEFAULT_TOKEN);
        if (token != null && !token.isBlank() && !token.equals(DEFAULT_TOKEN)) {
            return;
        }

        byte[] randomBytes = new byte[32];
        new SecureRandom().nextBytes(randomBytes);
        String generatedToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        minecraftConfig.set("rest-api.token", generatedToken);
        saveMinecraftConfig();

        getLogger().warning(messages.get("token-generated"));
    }

    private void cleanupExpiredWhitelistEntries() {
        long now = System.currentTimeMillis();
        for (WhitelistEntry entry : new ArrayList<>(whitelistApi.getAll())) {
            if (entry.isPermanent() || entry.getExpiresAt() <= 0 || entry.getExpiresAt() > now) {
                continue;
            }

            whitelistApi.removePlayer(entry.getUuid());
            accountHandler.removeAccount(entry.getName());

            Player player = Bukkit.getPlayer(entry.getUuid());
            if (player != null && player.isOnline()) {
                player.kick(Component.text(messages.get("discord.whitelist.kick_expired")));
            }
        }
    }

    private void loadConfigs() {
        File configDirectory = new File(getDataFolder(), "config");
        if (!configDirectory.exists() && !configDirectory.mkdirs()) {
            throw new IllegalStateException("Could not create config directory: " + configDirectory);
        }

        File minecraftFile = new File(configDirectory, "config.yml");
        File discordFile = new File(configDirectory, "discord.yml");
        if (!minecraftFile.exists()) {
            saveResource("config/config.yml", false);
            migrateLegacyConfig(minecraftFile, discordFile);
        }
        if (!discordFile.exists()) {
            saveResource("config/discord.yml", false);
        }

        minecraftConfig = YamlConfiguration.loadConfiguration(minecraftFile);
        discordConfig = YamlConfiguration.loadConfiguration(discordFile);
    }

    private void migrateLegacyConfig(File minecraftFile, File discordFile) {
        File legacyFile = new File(getDataFolder(), "config.yml");
        if (!legacyFile.exists()) {
            return;
        }

        FileConfiguration legacy = YamlConfiguration.loadConfiguration(legacyFile);
        FileConfiguration minecraft = YamlConfiguration.loadConfiguration(minecraftFile);
        FileConfiguration discord = YamlConfiguration.loadConfiguration(discordFile);
        copySection(legacy, minecraft, "rest-api");
        copySection(legacy, minecraft, "application");
        copySection(legacy, discord, "discord");
        saveConfigFile(minecraftFile, minecraft);
        saveConfigFile(discordFile, discord);
    }

    private void copySection(FileConfiguration source, FileConfiguration target, String section) {
        if (source.isConfigurationSection(section)) {
            target.set(section, source.getConfigurationSection(section).getValues(true));
        }
    }

    private void saveConfigFile(String name, FileConfiguration config) {
        saveConfigFile(new File(new File(getDataFolder(), "config"), name), config);
    }

    private void saveConfigFile(File file, FileConfiguration config) {
        try {
            config.save(file);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not save config file: " + file, exception);
        }
    }
}