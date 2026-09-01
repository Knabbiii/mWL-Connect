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

import java.util.Objects;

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
        if (Objects.equals(e.getButton().getCustomId(), "toggle-whitelist")) {
            toggleWhitelist();
            e.editComponents(buildInfoContainer())
                    .useComponentsV2(true)
                    .queue();
        }
    }

    private @NonNull Container buildInfoContainer() {
        boolean whitelistEnabled = isWhitelistEnabled();
        int totalEntries = getTotalWhitelistEntries();
        int permanentEntries = getPermanentWhitelistEntries();
        int temporaryEntries = totalEntries - permanentEntries;

        Button toggleWhitelistButton = whitelistEnabled
                ? Button.danger("toggle-whitelist", "Disable Whitelist")
                : Button.success("toggle-whitelist", "Enable Whitelist");

        return Container.of(
                TextDisplay.of("**Whitelist Info - " + getServerName() + "**"),
                Separator.createDivider(Separator.Spacing.SMALL),
                Section.of(
                        toggleWhitelistButton,
                        TextDisplay.of("Status: " + (whitelistEnabled ? "Enabled" : "Disabled"))
                ),
                Separator.createDivider(Separator.Spacing.SMALL),
                TextDisplay.of("Total entries: **" + totalEntries + "**"),
                TextDisplay.of("Permanent: **" + permanentEntries + "** | Temporary: **" + temporaryEntries + "**")
        );
    }

    private boolean isWhitelistEnabled() {
        return whitelistAPI.isWhitelistEnabled();
    }

    private int getTotalWhitelistEntries() {
        int total = 0;
        for (Object entry : whitelistAPI.getAll()) {
            if (isActiveEntry(entry)) {
                total++;
            }
        }
        return total;
    }

    private int getPermanentWhitelistEntries() {
        int permanentEntries = 0;
        for (Object entry : whitelistAPI.getAll()) {
            if (isActiveEntry(entry) && isPermanentEntry(entry)) {
                permanentEntries++;
            }
        }
        return permanentEntries;
    }

    private boolean isActiveEntry(Object entry) {
        if (entry == null) {
            return false;
        }
        if (isPermanentEntry(entry)) {
            return true;
        }

        try {
            Object value = entry.getClass().getMethod("getExpiresAt").invoke(entry);
            return value instanceof Number number && number.longValue() > System.currentTimeMillis();
        } catch (ReflectiveOperationException ignored) {
            return true;
        }
    }

    private boolean isPermanentEntry(Object entry) {
        if (entry == null) {
            return false;
        }

        try {
            Object value = entry.getClass().getMethod("isPermanent").invoke(entry);
            if (value instanceof Boolean bool) {
                return bool;
            }
        } catch (ReflectiveOperationException ignored) {
        }

        try {
            Object value = entry.getClass().getMethod("getPermanent").invoke(entry);
            if (value instanceof Boolean bool) {
                return bool;
            }
        } catch (ReflectiveOperationException ignored) {
        }

        try {
            Object value = entry.getClass().getMethod("getExpiresAt").invoke(entry);
            if (value instanceof Number number) {
                return number.longValue() < 0L;
            }
        } catch (ReflectiveOperationException ignored) {
        }

        try {
            Object value = entry.getClass().getDeclaredField("permanent").get(entry);
            if (value instanceof Boolean bool) {
                return bool;
            }
        } catch (ReflectiveOperationException ignored) {
        }

        try {
            Object value = entry.getClass().getDeclaredField("expiresAt").get(entry);
            if (value instanceof Number number) {
                return number.longValue() < 0L;
            }
        } catch (ReflectiveOperationException ignored) {
        }

        return false;
    }

    private String getServerName() {
        return MWLConnect.getPlugin(MWLConnect.class).getServer().getName();
    }

    private void toggleWhitelist() {
        boolean whitelistEnabled = isWhitelistEnabled();
        whitelistAPI.setWhitelistEnabled(!whitelistEnabled);
    }
}
