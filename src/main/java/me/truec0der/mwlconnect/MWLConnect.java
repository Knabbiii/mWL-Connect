package me.truec0der.mwlconnect;

import me.truec0der.mwhitelist.api.WhitelistAPI;
import me.truec0der.mwlconnect.config.RestApiConfig;
import me.truec0der.mwlconnect.rest.RestApiServer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public class MWLConnect extends JavaPlugin {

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
}
