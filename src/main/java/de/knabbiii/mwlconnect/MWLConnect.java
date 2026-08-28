package de.knabbiii.mwlconnect;

import de.knabbiii.mwlconnect.config.Messages;
import de.knabbiii.mwlconnect.discord.main.DCBot;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public class MWLConnect extends JavaPlugin {
    private final Messages messages = new Messages(this);;
    DCBot bot = new DCBot(messages);
    private WhitelistAPI whitelistApi;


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

        // REST API und Discord Bot werden jeweils in ihren eigenen Branches ergaenzt.
    }

    @Override
    public void onDisable() {
        DCBot.getInstance().shutdownBot();
    }

    public WhitelistAPI getWhitelistApi() {
        return whitelistApi;
    }

    private void initDiscordBot() {
        bot.initDCBot(getConfig().getString("discord.token"));
    }
}
