package org.drinko.service;

import discord4j.core.GatewayDiscordClient;
import discord4j.core.event.domain.guild.GuildCreateEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
public class ServerAvailability {
    private final Mono<Void> ready;

    public ServerAvailability(GatewayDiscordClient client, @Value("${DISCORD_GUILD_ID:0}") long guildId) {
        // Subscribe to joins before reading the cache so an invite during startup is not lost.
        ready = guildId == 0 ? Mono.empty() : Flux.merge(
                client.getEventDispatcher().on(GuildCreateEvent.class).map(GuildCreateEvent::getGuild),
                client.getGuilds())
                .filter(guild -> guild.getId().asLong() == guildId)
                .next().then().cache();
    }

    public Mono<Void> ready() {
        return ready;
    }
}
