package de.knabbiii.mwlconnect.discord.listeners;

import de.knabbiii.mwlconnect.config.Messages;
import de.knabbiii.mwlconnect.utils.AccountHandler;
import de.knabbiii.mwlconnect.utils.DurationParser;
import de.knabbiii.mwlconnect.utils.TempbanManager;
import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.textinput.TextInput;
import net.dv8tion.jda.api.components.textinput.TextInputStyle;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.UserContextInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.modals.Modal;
import org.jspecify.annotations.NonNull;

public class TempbanListener extends ListenerAdapter {

    private final Messages messages;
    private final TempbanManager tempbanManager;
    private final AccountHandler accountHandler;

    public TempbanListener(Messages messages, TempbanManager tempbanManager, AccountHandler accountHandler) {
        this.messages = messages;
        this.tempbanManager = tempbanManager;
        this.accountHandler = accountHandler;
    }

    @Override
    public void onSlashCommandInteraction(@NonNull SlashCommandInteractionEvent e) {
        if ("tempban".equals(e.getName())) {
            handleTempbanSlash(e);
        } else if ("unban".equals(e.getName())) {
            handleUnbanSlash(e);
        }
    }

    @Override
    public void onUserContextInteraction(@NonNull UserContextInteractionEvent e) {
        if (!"Tempban".equalsIgnoreCase(e.getName())) {
            return;
        }

        String targetUserId = e.getTarget().getId();
        Modal modal = Modal.create("tempban-modal:" + targetUserId, messages.get("discord.tempban.modal.title"))
                .addComponents(
                        Label.of(
                                messages.get("discord.tempban.modal.duration_label"),
                                TextInput.create("duration", TextInputStyle.SHORT)
                                        .setPlaceholder(messages.get("discord.tempban.modal.duration_placeholder"))
                                        .setRequired(true)
                                        .build()
                        ),
                        Label.of(
                                messages.get("discord.tempban.modal.reason_label"),
                                TextInput.create("reason", TextInputStyle.PARAGRAPH)
                                        .setPlaceholder(messages.get("discord.tempban.modal.reason_placeholder"))
                                        .setRequired(false)
                                        .setMaxLength(1000)
                                        .build()
                        )
                )
                .build();

        e.replyModal(modal).queue();
    }

    @Override
    public void onModalInteraction(@NonNull ModalInteractionEvent e) {
        String modalId = e.getModalId();
        if (modalId == null || !modalId.startsWith("tempban-modal:")) {
            return;
        }

        if (e.getGuild() == null) {
            return;
        }

        e.deferReply(true).queue();

        String targetUserId = modalId.substring("tempban-modal:".length());
        String durationStr = e.getValue("duration") != null ? e.getValue("duration").getAsString().trim() : "";
        String reason = e.getValue("reason") != null ? e.getValue("reason").getAsString().trim() : null;

        long durationMs = DurationParser.parseMillis(durationStr);
        if (durationMs <= 0) {
            e.getHook().editOriginal(messages.get("discord.tempban.duration_invalid")).queue();
            return;
        }

        tempbanManager.issueTempban(e.getGuild(), e.getUser(), targetUserId, null, durationMs, reason)
                .thenAccept(result -> e.getHook().editOriginal(result.message()).queue());
    }

    private void handleTempbanSlash(@NonNull SlashCommandInteractionEvent e) {
        if (e.getGuild() == null) {
            e.reply(messages.get("discord.application.guild_only")).setEphemeral(true).queue();
            return;
        }

        e.deferReply(true).queue();

        OptionMapping userOpt = e.getOption("user");
        OptionMapping playerOpt = e.getOption("player");
        OptionMapping durationOpt = e.getOption("duration");
        OptionMapping reasonOpt = e.getOption("reason");

        String discordUserId = userOpt != null ? userOpt.getAsUser().getId() : null;
        String playerName = playerOpt != null ? playerOpt.getAsString().trim() : null;
        String durationStr = durationOpt != null ? durationOpt.getAsString().trim() : "";
        String reason = reasonOpt != null ? reasonOpt.getAsString().trim() : null;

        if (discordUserId == null && playerName == null) {
            e.getHook().editOriginal(messages.get("discord.tempban.target_required")).queue();
            return;
        }

        long durationMs = DurationParser.parseMillis(durationStr);
        if (durationMs <= 0) {
            e.getHook().editOriginal(messages.get("discord.tempban.duration_invalid")).queue();
            return;
        }

        tempbanManager.issueTempban(e.getGuild(), e.getUser(), discordUserId, playerName, durationMs, reason)
                .thenAccept(result -> e.getHook().editOriginal(result.message()).queue());
    }

    private void handleUnbanSlash(@NonNull SlashCommandInteractionEvent e) {
        if (e.getGuild() == null) {
            e.reply(messages.get("discord.application.guild_only")).setEphemeral(true).queue();
            return;
        }

        e.deferReply(true).queue();

        OptionMapping userOpt = e.getOption("user");
        OptionMapping playerOpt = e.getOption("player");
        OptionMapping reasonOpt = e.getOption("reason");

        String discordUserId = userOpt != null ? userOpt.getAsUser().getId() : null;
        String playerName = playerOpt != null ? playerOpt.getAsString().trim() : null;
        String reason = reasonOpt != null ? reasonOpt.getAsString().trim() : "Unbanned by moderator";

        if (discordUserId == null && playerName == null) {
            e.getHook().editOriginal(messages.get("discord.tempban.target_required")).queue();
            return;
        }

        String targetDisplay = playerName != null ? playerName : "<@" + discordUserId + ">";

        tempbanManager.unban(e.getGuild(), e.getUser(), discordUserId, playerName, reason)
                .thenAccept(success -> {
                    if (success) {
                        e.getHook().editOriginal(messages.get("discord.tempban.unban_success", "target", targetDisplay)).queue();
                    } else {
                        e.getHook().editOriginal(messages.get("discord.tempban.not_banned", "target", targetDisplay)).queue();
                    }
                });
    }
}
