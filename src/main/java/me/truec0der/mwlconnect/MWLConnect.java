package me.truec0der.mwlconnect;

import me.truec0der.mwhitelist.api.WhitelistAPI;
import me.truec0der.mwlconnect.config.RestApiConfig;
import me.truec0der.mwlconnect.rest.RestApiServer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.security.SecureRandom;
import java.util.Base64;

public class MWLConnect extends JavaPlugin {

    private static final String DEFAULT_TOKEN = "GENERATED_ON_FIRST_START";

    private WhitelistAPI whitelistApi;
    private RestApiServer restApiServer;

    @Override
    public void onEnable() {
        RegisteredServiceProvider<WhitelistAPI> provider =
                Bukkit.getServicesManager().getRegistration(WhitelistAPI.class);

        if (provider == null) {
            getLogger().severe("mWL-Updated wurde nicht gefunden! mWL-Connect wird deaktiviert.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        whitelistApi = provider.getProvider();

        saveDefaultConfig();
        reloadConfig();
        ensureRestApiToken();

        RestApiConfig restApiConfig = new RestApiConfig(getConfig());
        if (restApiConfig.isEnabled()) {
            restApiServer = new RestApiServer(this, whitelistApi, restApiConfig);
            restApiServer.start();
        }
    }

    @Override
    public void onDisable() {
        if (restApiServer != null) {
            restApiServer.stop();
        }
    }

    public WhitelistAPI getWhitelistApi() {
        return whitelistApi;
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

        getLogger().warning("Kein REST-API-Token gesetzt, es wurde automatisch einer generiert.");
        getLogger().warning("Token (steht auch in config.yml unter rest-api.token): " + generatedToken);
    }
}
