package org.drinko.listeners.commands;

import discord4j.core.GatewayDiscordClient;
import org.drinko.service.VoiceAccess;
import discord4j.core.event.domain.interaction.ChatInputInteractionEvent;
import org.drinko.commands.SlashCommand;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.List;

@Component
public class SlashCommandListener {

    private final Collection<SlashCommand> commands;

    private final VoiceAccess access;

    public SlashCommandListener(VoiceAccess access, List<SlashCommand> slashCommands, GatewayDiscordClient client) {
        commands = slashCommands;

        this.access = access;
        client.on(ChatInputInteractionEvent.class, this::handle).subscribe();
    }


    public Mono<Void> handle(ChatInputInteractionEvent event) {
        //Convert our list to a flux that we can iterate through
        return Flux.fromIterable(commands)
                //Filter out all commands that don't match the name this event is for
                .filter(command -> command.getName().equals(event.getCommandName()))
                //Get the first (and only) item in the flux that matches our filter
                .next()
                //Have our command class handle all logic related to its specific command.
                .flatMap(command -> access.allowed(event.getInteraction(),
                        command.getName().equals("play") || command.getName().equals("dj"))
                        .flatMap(allowed -> allowed ? command.handle(event)
                                : event.reply("Join my voice channel first. Use /play to start a session.").withEphemeral(true)));
    }
}
