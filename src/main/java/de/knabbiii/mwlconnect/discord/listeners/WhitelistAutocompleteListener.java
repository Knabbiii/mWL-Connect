package de.knabbiii.mwlconnect.discord.listeners;

import de.knabbiii.mwlconnect.MWLConnect;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import net.dv8tion.jda.api.events.interaction.command.CommandAutoCompleteInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.Command;
import org.bukkit.Bukkit;
import org.jspecify.annotations.NonNull;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class WhitelistAutocompleteListener extends ListenerAdapter {
    private final WhitelistAPI whitelistApi;

    public WhitelistAutocompleteListener(WhitelistAPI whitelistApi) {
        this.whitelistApi = whitelistApi;
    }

    @Override
    public void onCommandAutoCompleteInteraction(@NonNull CommandAutoCompleteInteractionEvent e) {
        if (!"whitelist".equals(e.getName()) || !"user".equals(e.getSubcommandGroup())) {
            return;
        }

        String subcommand = e.getSubcommandName();
        if (subcommand == null || ("add".equals(subcommand) || "check".equals(subcommand))) {
            return;
        }

        if (!"name".equals(e.getFocusedOption().getName())) {
            return;
        }

        String input = e.getFocusedOption().getValue();
        Bukkit.getScheduler().runTask(MWLConnect.getPlugin(MWLConnect.class), () -> {
            List<Command.Choice> choices = new ArrayList<>();
            for (Object entry : whitelistApi.getAll()) {
                if (!isActiveEntry(entry)) {
                    continue;
                }
                String name = resolveName(entry);
                if (name == null || name.isBlank()) {
                    continue;
                }
                if (!input.isBlank() && !name.toLowerCase(Locale.ROOT).contains(input.toLowerCase(Locale.ROOT))) {
                    continue;
                }
                choices.add(new Command.Choice(name, name));
                if (choices.size() >= 25) {
                    break;
                }
            }
            e.replyChoices(choices).queue();
        });
    }

    private boolean isActiveEntry(Object entry) {
        if (entry == null) {
            return false;
        }
        try {
            Object permanent = entry.getClass().getMethod("isPermanent").invoke(entry);
            if (permanent instanceof Boolean bool && bool) {
                return true;
            }
            Object expiresAt = entry.getClass().getMethod("getExpiresAt").invoke(entry);
            return expiresAt instanceof Number number && number.longValue() > System.currentTimeMillis();
        } catch (ReflectiveOperationException ignored) {
            return true;
        }
    }

    private String resolveName(Object entry) {
        if (entry == null) {
            return null;
        }

        for (String methodName : List.of("getName", "name")) {
            try {
                Method method = entry.getClass().getMethod(methodName);
                Object value = method.invoke(entry);
                if (value != null) {
                    return value.toString();
                }
            } catch (ReflectiveOperationException ignored) {
            }
        }

        try {
            Field field = entry.getClass().getDeclaredField("name");
            field.setAccessible(true);
            Object value = field.get(entry);
            if (value != null) {
                return value.toString();
            }
        } catch (ReflectiveOperationException ignored) {
        }

        return null;
    }
}
