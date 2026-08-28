package de.knabbiii.mwlconnect.discord.listeners;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.section.Section;
import net.dv8tion.jda.api.components.selections.EntitySelectMenu;
import net.dv8tion.jda.api.components.separator.Separator;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.EntitySelectInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.jspecify.annotations.NonNull;

import java.io.File;
import java.io.FileWriter;
import java.io.FileReader;
import java.io.IOException;
import java.util.Objects;

public class SetupListener extends ListenerAdapter {
    Container setupContainer;
    private final Messages messages;

    public SetupListener(Messages messages) {
        this.messages = messages;
    }

    @Override
    public void onSlashCommandInteraction(@NonNull SlashCommandInteractionEvent e) {
        if (e.getName().equals("setup")) {
            setupContainer = Container.of(
                    TextDisplay.of("**Setup-Menu**"),
                    Separator.createDivider(Separator.Spacing.SMALL),

                    Section.of(
                            Button.primary("setupLogChannel", "Log Channel"),
                            TextDisplay.of("**Log-Channel**")
                    ),

                    Separator.createDivider(Separator.Spacing.SMALL),
                    Section.of(
                            Button.primary("setupBewerbungsChannel", "Application Channel"),
                            TextDisplay.of("**Bewerbungs-Channel**")
                    ),
                    Separator.createDivider(Separator.Spacing.SMALL),
                    Section.of(
                            Button.primary("setupReviewChannel", "Review Channel"),
                            TextDisplay.of("**Review-Channel**")
                    ),
                    ActionRow.of(Button.danger("closeSetup", "Close"))
            );
            e.replyComponents(setupContainer)
                    .setEphemeral(true)
                    .useComponentsV2(true)
                    .queue();
        }
    }


    @Override
    public void onButtonInteraction(@NonNull ButtonInteractionEvent e) {
        String componentID = e.getComponentId();
        //LogChannel Setup Handler
        switch (componentID) {
            case "setupLogChannel" -> {
                Container logChannelContainer = Container.of(
                        TextDisplay.of(messages.get("discord.setupMenu.logChannelMsg")),
                        ActionRow.of(EntitySelectMenu.create("chooseLogChannel", EntitySelectMenu.SelectTarget.CHANNEL).build())
                );

                e.editComponents(logChannelContainer)
                        .useComponentsV2(true)
                        .queue();
            }

            case "setupBewerbungsChannel" -> {
                Container applicationChannelContainer = Container.of(
                        TextDisplay.of(messages.get("discord.setupMenu.applicationChannelMsg")),
                        ActionRow.of(EntitySelectMenu.create("chooseApplicationChannel", EntitySelectMenu.SelectTarget.CHANNEL).build())
                );

                e.editComponents(applicationChannelContainer)
                        .useComponentsV2(true)
                        .queue();
            }

            case "setupReviewChannel" -> {
                Container reviewChannelContainer = Container.of(
                        TextDisplay.of(messages.get("discord.setupMenu.reviewChannelMsg")),
                        ActionRow.of(EntitySelectMenu.create("chooseReviewChannel", EntitySelectMenu.SelectTarget.CHANNEL).build())
                );

                e.editComponents(reviewChannelContainer)
                        .useComponentsV2(true)
                        .queue();
            }

            case "closeSetup" -> {
                e.deferEdit().queue();
                e.getMessage().delete().queue();
            }
        }
    }

    @Override
    public void onEntitySelectInteraction(@NonNull EntitySelectInteractionEvent e) {
        switch (e.getComponentId()) {
            case "chooseLogChannel" -> handleChannelSelection(e, "LogChannel", "Log channel");
            case "chooseApplicationChannel" -> handleChannelSelection(e, "ApplicationChannel", "Application channel");
            case "chooseReviewChannel" -> handleChannelSelection(e, "ReviewChannel", "Review channel");
        }
    }

    private void handleChannelSelection(@NonNull EntitySelectInteractionEvent e, String channelType, String label) {
        String channelID = e.getValues().get(0).getId();
        insertChannelInfo(channelID, Objects.requireNonNull(e.getGuild()).getId(), channelType);

        Container confirmation = Container.of(TextDisplay.of(label + " set to <#" + channelID + ">"));
        e.editComponents(confirmation)
                .useComponentsV2(true)
                .queue();
    }


    private void insertChannelInfo(String channelID, String guildID, String channelType) {
        checkForJSON();

        File file = getJSONFile();
        JsonArray guilds;

        try (FileReader reader = new FileReader(file)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            guilds = parsed.isJsonArray() ? parsed.getAsJsonArray() : new JsonArray();
        } catch (IOException e) {
            guilds = new JsonArray();
        }
        
        JsonObject guildEntry = null;
        for (JsonElement element : guilds) {
            JsonObject obj = element.getAsJsonObject();
            if (obj.has("guildID") && obj.get("guildID").getAsString().equals(guildID)) {
                guildEntry = obj;
                break;
            }
        }

        if (guildEntry == null) {
            guildEntry = new JsonObject();
            guildEntry.addProperty("guildID", guildID);
            guilds.add(guildEntry);
        }

        guildEntry.addProperty(channelType, channelID);

        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        try (FileWriter writer = new FileWriter(file)) {
            gson.toJson(guilds, writer);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private boolean checkForJSON() {
        File file = getJSONFile();
        if (!file.exists()) {
            generateJSON();
        }
        return file.exists();
    }

    public void generateJSON() {
        if (getJSONFile().exists()) return;
        Gson gson = new GsonBuilder().setPrettyPrinting().create();

        File file = getJSONFile();
        file.getParentFile().mkdirs();
        try (FileWriter writer = new FileWriter(file)) {
            gson.toJson(new JsonArray(), writer);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private File getJSONFile() {
        return new File(MWLConnect.getPlugin(MWLConnect.class).getDataFolder(), "channels.json");
    }
}
