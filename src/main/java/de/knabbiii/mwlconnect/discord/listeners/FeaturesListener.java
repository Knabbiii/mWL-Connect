package de.knabbiii.mwlconnect.discord.listeners;

import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.section.Section;
import net.dv8tion.jda.api.components.separator.Separator;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.jspecify.annotations.NonNull;

public class FeaturesListener extends ListenerAdapter {
    private final Messages messages;
    private final WhitelistAPI whitelistApi;

    public FeaturesListener(Messages messages, WhitelistAPI whitelistApi) {
        this.messages = messages;
        this.whitelistApi = whitelistApi;
    }

    @Override
    public void onSlashCommandInteraction(@NonNull SlashCommandInteractionEvent e) {
        if (!"features".equals(e.getName())) {
            return;
        }
        if (e.getGuild() == null) {
            e.reply(messages.get("discord.application.guild_only")).setEphemeral(true).queue();
            return;
        }
        e.replyComponents(buildFeaturesContainer())
                .setEphemeral(true)
                .useComponentsV2(true)
                .queue();
    }

    @Override
    public void onButtonInteraction(@NonNull ButtonInteractionEvent e) {
        switch (e.getComponentId()) {
            case "features-toggle-app" -> toggleApplication(e);
            case "features-toggle-whitelist" -> toggleWhitelist(e);
            case "features-close" -> {
                e.deferEdit().queue();
                if (e.getMessage() != null) {
                    e.getMessage().delete().queue(null, ignored -> {});
                }
            }
            default -> {
            }
        }
    }

    private void toggleApplication(ButtonInteractionEvent e) {
        var config = MWLConnect.getPlugin(MWLConnect.class).getDiscordConfig();
        boolean enabled = !config.getBoolean("application.enabled", false);
        config.set("application.enabled", enabled);
        MWLConnect.getPlugin(MWLConnect.class).saveDiscordConfig();
        e.editComponents(buildFeaturesContainer()).useComponentsV2(true).queue();
    }

    private void toggleWhitelist(ButtonInteractionEvent e) {
        boolean enabled = !whitelistApi.isWhitelistEnabled();
        whitelistApi.setWhitelistEnabled(enabled);
        e.editComponents(buildFeaturesContainer()).useComponentsV2(true).queue();
    }

    private Container buildFeaturesContainer() {
        var config = MWLConnect.getPlugin(MWLConnect.class).getDiscordConfig();
        boolean applicationEnabled = config.getBoolean("application.enabled", false);
        boolean whitelistEnabled = whitelistApi.isWhitelistEnabled();

        return Container.of(
                TextDisplay.of("**" + messages.get("discord.features.title") + "**"),
                Separator.createDivider(Separator.Spacing.SMALL),
                Section.of(
                        Button.primary("features-toggle-app", applicationEnabled
                                ? messages.get("discord.manage.disable_application")
                                : messages.get("discord.manage.enable_application")),
                        TextDisplay.of("**" + messages.get("discord.manage.feature_application") + "**: "
                                + statusLabel(applicationEnabled))
                ),
                Section.of(
                        Button.primary("features-toggle-whitelist", whitelistEnabled
                                ? messages.get("discord.manage.disable_whitelist")
                                : messages.get("discord.manage.enable_whitelist")),
                        TextDisplay.of("**" + messages.get("discord.manage.feature_whitelist") + "**: "
                                + statusLabel(whitelistEnabled))
                ),
                ActionRow.of(Button.danger("features-close", messages.get("discord.manage.close")))
        );
    }

    private String statusLabel(boolean enabled) {
        return enabled ? messages.get("discord.manage.enabled") : messages.get("discord.manage.disabled");
    }
}
