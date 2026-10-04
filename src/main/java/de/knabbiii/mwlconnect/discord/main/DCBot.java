package de.knabbiii.mwlconnect.discord.main;

import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import de.knabbiii.mwlconnect.discord.listeners.*;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.interactions.InteractionContextType;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandGroupData;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.utils.cache.CacheFlag;

import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public class DCBot {

    private static final Logger LOGGER = Logger.getLogger("DiscordBot");
    private final SetupListener setupListener;
    private final ManageListener manageListener;
    private final FeaturesListener featuresListener;
    private final ApplicationListener applicationListener;
    private final InfoListener infoListener;
    private final WhitelistListener whitelistListener;
    private final WhitelistAutocompleteListener whitelistAutocompleteListener;
    private final TempbanListener tempbanListener;

    private final Messages messages;
    private JDA jda;
    private String guildID;

    public DCBot(Messages messages, WhitelistAPI whitelistApi) {
        this.messages = messages;
        this.setupListener = new SetupListener(messages);
        this.manageListener = new ManageListener(messages, MWLConnect.getPlugin(MWLConnect.class).getWhitelistApi(),
                MWLConnect.getPlugin(MWLConnect.class).getAccountHandler());
        this.featuresListener = new FeaturesListener(messages, MWLConnect.getPlugin(MWLConnect.class).getWhitelistApi());
        this.applicationListener = new ApplicationListener(messages, MWLConnect.getPlugin(MWLConnect.class).getAccountHandler());
        this.infoListener = new InfoListener(messages, MWLConnect.getPlugin(MWLConnect.class).getWhitelistApi());
        this.whitelistListener = new WhitelistListener(messages, MWLConnect.getPlugin(MWLConnect.class).getWhitelistApi(),
                MWLConnect.getPlugin(MWLConnect.class).getAccountHandler());
        this.whitelistAutocompleteListener = new WhitelistAutocompleteListener(MWLConnect.getPlugin(MWLConnect.class).getWhitelistApi());
        this.tempbanListener = new TempbanListener(messages, MWLConnect.getPlugin(MWLConnect.class).getTempbanManager(),
                MWLConnect.getPlugin(MWLConnect.class).getAccountHandler());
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
        builder.addEventListeners(manageListener);
        builder.addEventListeners(featuresListener);
        builder.addEventListeners(applicationListener);
        builder.addEventListeners(whitelistListener);
        builder.addEventListeners(whitelistAutocompleteListener);
        builder.addEventListeners(infoListener);
        builder.addEventListeners(tempbanListener);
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
                        //Setup Command
                        Commands.slash("setup", "Open the setup menu")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED),

                        Commands.slash("manage", "Open the management panel")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED),

                        Commands.slash("features", "Manage plugin features")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED),

                        Commands.slash("unlock", "Reset an application lock for a user")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED)
                                .addOption(OptionType.USER, "user", "The user whose application lock should be reset", true),

                        // Info Command
                        Commands.slash("info", "Shows the current configuration")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED),

                        // Whitelist Commands grouped under /whitelist user
                        Commands.slash("whitelist", "Whitelist Players via Command")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED)
                                .addSubcommandGroups(
                                        new SubcommandGroupData("user", "Manage whitelist entries for a user")
                                                .addSubcommands(
                                                        // Adds Player to the Whitelist via Command
                                                        new SubcommandData("add", "Add a player to the whitelist")
                                                                .addOption(OptionType.STRING, "name", "The name of the player to whitelist", true)
                                                                .addOption(OptionType.USER, "user", "The Discord user linked to this Minecraft account", false)
                                                                .addOption(OptionType.STRING, "uuid", "The UUID of the player to whitelist", false),


                                                        // Removes Player from the Whitelist via Command
                                                        new SubcommandData("remove", "Remove a player from the whitelist")
                                                                .addOption(OptionType.STRING, "name", "The name of the player to whitelist temporarily", true, true)
                                                                .addOption(OptionType.STRING, "uuid", "The UUID of the player to remove from the whitelist", false),


                                                        // Adds Player temporarily to the Whitelist via Command
                                                        new SubcommandData("addtemp", "Add a player to the whitelist temporarily")
                                                                .addOption(OptionType.STRING, "name", "The name of the player to whitelist temporarily", true, true)
                                                                .addOption(OptionType.STRING, "duration", "Duration, e.g. 2d 4h 30m 10s", true)
                                                                .addOption(OptionType.USER, "user", "The Discord user linked to this Minecraft account", false)
                                                                .addOption(OptionType.STRING, "uuid", "The UUID of the player to whitelist temporarily", false),



                                                        // Sets Player temp Whitelist time via Command
                                                        new SubcommandData("settemp", "Set a player's temporary whitelist status")
                                                                .addOption(OptionType.STRING, "name", "The name of the player to set the temporary whitelist status for", true, true)
                                                                .addOption(OptionType.STRING, "duration", "Duration, e.g. 2d 4h 30m 10s", true)
                                                                .addOption(OptionType.STRING, "uuid", "The UUID of the player to set the temporary whitelist status for", false),


                                                        // Extends Player temp Whitelist time via Command
                                                        new SubcommandData("extendtemp", "Extend a player's temporary whitelist status")
                                                                .addOption(OptionType.STRING, "name", "The name of the player to extend the temporary whitelist status for", true, true)
                                                                .addOption(OptionType.STRING, "duration", "Duration, e.g. 2d 4h 30m 10s", true)
                                                                .addOption(OptionType.STRING, "uuid", "The UUID of the player to extend the temporary whitelist status for", false),


                                                        // Gets Player Whitelist status via Command
                                                        new SubcommandData("check", "Get a player's whitelist status")
                                                                .addOption(OptionType.STRING, "name", "The name of the player to get the temporary whitelist status for", true)
                                                                .addOption(OptionType.STRING, "uuid", "The UUID of the player to get the temporary whitelist status for", false)
                                                )
                                ),

                        // User Context Commands
                        Commands.user("Whitelist permanent")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED),

                        Commands.user("Whitelist temporär")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED),

                        Commands.user("Whitelist verlängern")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED),

                        Commands.user("Whitelist entfernen")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED),

                        // Tempban Commands
                        Commands.slash("tempban", "Temporarily ban a player and apply restrictions")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED)
                                .addOption(OptionType.STRING, "duration", "Duration, e.g. 2d 4h 30m 10s", true)
                                .addOption(OptionType.USER, "user", "The Discord user to tempban", false)
                                .addOption(OptionType.STRING, "player", "The Minecraft player name to tempban", false)
                                .addOption(OptionType.STRING, "reason", "Reason for the tempban", false),

                        Commands.slash("unban", "Unban a player or user")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED)
                                .addOption(OptionType.USER, "user", "The Discord user to unban", false)
                                .addOption(OptionType.STRING, "player", "The Minecraft player name to unban", false)
                                .addOption(OptionType.STRING, "reason", "Reason for unbanning", false),

                        Commands.user("Tempban")
                                .setContexts(InteractionContextType.GUILD)
                                .setDefaultPermissions(DefaultMemberPermissions.DISABLED)
                ).queue();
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
