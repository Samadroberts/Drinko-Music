package org.drinko.service;

import discord4j.core.object.command.Interaction;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
public class VoiceAccess {
    @Value("${DISCORD_GUILD_ID:0}")
    private long guildId;

    public Mono<Boolean> allowed(Interaction interaction, boolean canJoin) {
        var guild = interaction.getGuildId();
        var member = interaction.getMember();
        if (guild.isEmpty() || member.isEmpty() || (guildId != 0 && guild.get().asLong() != guildId)) {
            return Mono.just(false);
        }
        return member.get().getVoiceState().flatMap(state -> Mono.justOrEmpty(state.getChannelId()))
                .flatMap(channel -> interaction.getClient().getVoiceConnectionRegistry()
                        .getVoiceConnection(guild.get())
                        .flatMap(connection -> connection.getChannelId().map(channel::equals).defaultIfEmpty(false))
                        .defaultIfEmpty(canJoin))
                .defaultIfEmpty(false);
    }
}
