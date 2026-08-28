package de.knabbiii.mwlconnect.discord.main;

import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import de.knabbiii.mwlconnect.discord.listeners.SetupListener;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.utils.cache.CacheFlag;

import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public class DCBot {

    private static DCBot instance;
    private static final Logger LOGGER = Logger.getLogger("DiscordBot");
    private JDA jda;
    private final SetupListener setupListener = new SetupListener();
    private final Messages messages;

    public DCBot(Messages messages) {
        this.messages = messages;
        instance = this;
    }

    public void initDCBot(String token) {
        if (token == null || token.trim().isEmpty()) {
            LOGGER.warning(messages.get("not_or_invalid_token"));
            return;
        }

        if (this.jda != null) {
            shutdownBot();
        }

        try {
            JDABuilder builder = JDABuilder.createDefault(token.trim())
                    .enableIntents(GatewayIntent.GUILD_MEMBERS, GatewayIntent.MESSAGE_CONTENT)
                    .disableCache(CacheFlag.VOICE_STATE, CacheFlag.ACTIVITY);

            registerEvents(builder);

            this.jda = builder.build();

            setupListener.generateJSON();

            registerCommands();
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, messages.get("init_error"), e);
        }
    }


    private void registerEvents(JDABuilder builder) {
        // Hier Listener registrieren, z.B. builder.addEventListeners(...)
    }

    private void registerCommands() {
        if (this.jda == null) return;
        // Hier Slash-Commands registrieren, z.B. this.jda.updateCommands()
    }

    public void shutdownBot() {
        if (this.jda != null) {
            try {
                this.jda.shutdown();
                if (!this.jda.awaitShutdown(5, TimeUnit.SECONDS)) {
                    this.jda.shutdownNow();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                this.jda.shutdownNow();
            } finally {
                this.jda = null;
            }
            LOGGER.info(messages.get("shutdown"));
        }
    }

    public JDA getJda() {
        return jda;
    }

    public static DCBot getInstance() {
        return instance;
    }

}
