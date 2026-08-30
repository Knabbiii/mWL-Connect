package de.knabbiii.mwlconnect;

import de.knabbiii.mwlconnect.config.Messages;
import de.knabbiii.mwlconnect.config.RestApiConfig;
import de.knabbiii.mwlconnect.discord.main.DCBot;
import de.knabbiii.mwlconnect.rest.RestApiServer;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.security.SecureRandom;
import java.util.Base64;

public class MWLConnect extends JavaPlugin {

    private static final String DEFAULT_TOKEN = "GENERATED_ON_FIRST_START";

    private WhitelistAPI whitelistApi;
    private RestApiServer restApiServer;
    private Messages messages;
    private DCBot bot;


    @Override
    public void onEnable() {

        messages = new Messages(this);

        RegisteredServiceProvider<WhitelistAPI> provider =
                Bukkit.getServicesManager().getRegistration(WhitelistAPI.class);

        if (provider == null) {
            getLogger().severe(messages.get("plugin-not-found"));
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        whitelistApi = provider.getProvider();

        bot = new DCBot(messages, whitelistApi);   // whitelistApi jetzt mit übergeben

        saveDefaultConfig();
        reloadConfig();
        ensureRestApiToken();
        initDiscordBot();

        RestApiConfig restApiConfig = new RestApiConfig(getConfig());
        if (restApiConfig.isEnabled()) {
            restApiServer = new RestApiServer(this, whitelistApi, restApiConfig, messages);
            restApiServer.start();
        }
    }

    @Override
    public void onDisable() {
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

    private void initDiscordBot() {
        bot.initDCBot(getConfig().getString("discord.token"), getConfig().getString("discord.guildID"));
    }

    private void ensureRestApiToken() {
        String token = getConfig().getString("rest-api.token", DEFAULT_TOKEN);
        if (token != null && !token.isBlank() && !token.equals(DEFAULT_TOKEN)) {
            return;
        }

        byte[] randomBytes = new byte[32];
        new SecureRandom().nextBytes(randomBytes);
        String generatedToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        getConfig().set("rest-api.token", generatedToken);
        saveConfig();

        getLogger().warning(messages.get("token-generated"));
    }
}