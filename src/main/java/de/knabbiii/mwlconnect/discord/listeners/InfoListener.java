package de.knabbiii.mwlconnect.discord.listeners;

import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.section.Section;
import net.dv8tion.jda.api.components.separator.Separator;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.jspecify.annotations.NonNull;

public class InfoListener extends ListenerAdapter {
    private final Messages messages;
    private final WhitelistAPI whitelistAPI;

    public InfoListener(Messages messages, WhitelistAPI whitelistAPI) {
        this.messages = messages;
        this.whitelistAPI = whitelistAPI;
    }


    @Override
    public void onSlashCommandInteraction(@NonNull SlashCommandInteractionEvent e) {
        if (e.getName().equals("info")) {
            e.replyComponents(buildInfoContainer())
                    .setEphemeral(true)
                    .useComponentsV2(true)
                    .queue();
        }
    }

    @Override
    public void onButtonInteraction(@NonNull ButtonInteractionEvent e) {
        switch (e.getButton().getCustomId()) {
            case "toggle-whitelist":
                toggleWhitelist(e);
                e.editComponents(buildInfoContainer())
                        .useComponentsV2(true)
                        .queue();
                break;
        }
    }

    private @NonNull Container buildInfoContainer() {
        boolean whitelistEnabled = isWhitelistEnabled();

        Button toggleWhitelistButton = whitelistEnabled
                ? Button.danger("toggle-whitelist", "Disable Whitelist")
                : Button.success("toggle-whitelist", "Enable Whitelist");

        return Container.of(
                TextDisplay.of("**Whitelist Info - " + getServerName() + "**"),
                Separator.createDivider(Separator.Spacing.SMALL),
                Section.of(
                        toggleWhitelistButton,
                        TextDisplay.of("Whitelist is currently " + (whitelistEnabled ? "enabled" : "disabled"))
                ),
                Separator.createDivider(Separator.Spacing.SMALL),
                TextDisplay.of("Total whitelist entries: " + getTotalWhitelistEntries())
        );
    }

    private boolean isWhitelistEnabled() {
        return whitelistAPI.isWhitelistEnabled();
    }

    private int getTotalWhitelistEntries() {
        return whitelistAPI.getWhitelistSize();
    }

    private String getServerName() {
        return MWLConnect.getPlugin(MWLConnect.class).getServer().getName();
    }

    private void toggleWhitelist(ButtonInteractionEvent e) {
        boolean whitelistEnabled = isWhitelistEnabled();
        whitelistAPI.setWhitelistEnabled(!whitelistEnabled);
    }
}
