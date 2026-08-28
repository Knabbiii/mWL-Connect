package de.knabbiii.mwlconnect.discord.main;

import de.knabbiii.mwlconnect.config.Messages;
import de.knabbiii.mwlconnect.discord.listeners.SetupListener;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.interactions.InteractionContextType;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.utils.cache.CacheFlag;

import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public class DCBot {

    private static final Logger LOGGER = Logger.getLogger("DiscordBot");
    private final SetupListener setupListener;
    private final Messages messages;
    private JDA jda;
    private String guildID;

    public DCBot(Messages messages) {
        this.messages = messages;
        this.setupListener = new SetupListener(messages);
    }

    public void initDCBot(String token, String guildID) {
        this.guildID = guildID;

        if (token == null || token.trim().isEmpty()) {
            LOGGER.warning(messages.get("discord.bot.not_or_invalid_token"));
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
            this.jda.awaitReady();

            setupListener.generateJSON();

            registerCommands();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOGGER.log(Level.SEVERE, messages.get("discord.bot.init_error"), e);
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, messages.get("discord.bot.init_error"), e);
        }
    }


    private void registerEvents(JDABuilder builder) {
        builder.addEventListeners(setupListener);
    }

    private void registerCommands() {
        if (this.jda == null || guildID == null || guildID.isBlank()) return;

        Guild guild = this.jda.getGuildById(guildID);
        if (guild == null) {
            LOGGER.warning(messages.get("discord.bot.guild_not_found"));
            return;
        }

        guild.updateCommands()
                .addCommands(
                        Commands.slash("setup", "Open the setup menu")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED))
                .queue();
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
            LOGGER.info(messages.get("discord.bot.shutdown"));
        }
    }

    public JDA getJda() {
        return jda;
    }

}
