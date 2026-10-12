package de.knabbiii.mwlconnect.discord.listeners;

import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.textinput.TextInput;
import net.dv8tion.jda.api.components.textinput.TextInputStyle;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.UserContextInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.modals.Modal;
import org.jspecify.annotations.NonNull;

public class ContextListener extends ListenerAdapter {

    @Override
    public void onUserContextInteraction(@NonNull UserContextInteractionEvent e) {
        //Check for different User Context Interactions
        switch (e.getContext().name()) {
            case "remove-whitelist-context":
                generateModal("Remove Player from Whitelist", e.getUser().getIdLong(), e, true);
                break;
            case "add-whitelist-context":
                generateModal("Add Player to Whitelist", e.getUser().getIdLong(), e, false);
                break;
        }
    }

    @Override
    public void onModalInteraction(@NonNull ModalInteractionEvent e) {

    }

    public void generateModal(String title, Long userID, UserContextInteractionEvent e, boolean isRemoved) {

        TextInput.Builder mcName = TextInput.create("mcname-usercontext-modal", TextInputStyle.SHORT).setRequired(true);
        String concatModalIDAdd = "usrctxtadd-modal:" + userID;
        String concatModalIDRemove = "usrctxtrmv-modal:" +userID;
        Modal generatedModalAdd = Modal.create(concatModalIDAdd, title)
                .addComponents(Label.of("MC-Name", mcName.build())).build();

        Modal generatedModalRemove = Modal.create(concatModalIDRemove, title).build();


        if(isRemoved){

        }else {
        }
    }
}
