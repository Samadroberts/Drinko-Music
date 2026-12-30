package org.drinko.service;

import dev.lavalink.youtube.YoutubeSourceOptions;
import discord4j.common.util.Snowflake;
import discord4j.core.GatewayDiscordClient;
import discord4j.core.event.EventDispatcher;
import discord4j.core.event.domain.VoiceStateUpdateEvent;
import discord4j.core.object.VoiceState;
import discord4j.core.object.entity.User;
import discord4j.core.object.entity.channel.VoiceChannel;
import discord4j.core.spec.AudioChannelJoinSpec;
import discord4j.voice.VoiceConnection;
import discord4j.voice.VoiceConnectionRegistry;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.test.scheduler.VirtualTimeScheduler;

import java.time.Duration;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class VoiceConnectionServiceTest {
    @Test
    void returningListenerGetsFullGracePeriodAfterLeavingAgain() {
        var guild = Snowflake.of(1);
        var room = Snowflake.of(2);
        var client = mock(GatewayDiscordClient.class);
        var channel = mock(VoiceChannel.class);
        var connection = mock(VoiceConnection.class);
        var registry = mock(VoiceConnectionRegistry.class);
        var dispatcher = mock(EventDispatcher.class);
        var events = Sinks.many().unicast().<VoiceStateUpdateEvent>onBackpressureBuffer();
        when(client.getEventDispatcher()).thenReturn(dispatcher);
        when(dispatcher.on(VoiceStateUpdateEvent.class)).thenReturn(events.asFlux());
        when(client.getVoiceConnectionRegistry()).thenReturn(registry);
        when(registry.getVoiceConnection(guild)).thenReturn(Mono.empty());
        when(client.getChannelById(room)).thenReturn(Mono.just(channel));
        when(channel.getClient()).thenReturn(client);
        when(channel.getGuildId()).thenReturn(guild);
        when(channel.join(any(AudioChannelJoinSpec.class))).thenReturn(Mono.just(connection));
        when(channel.getVoiceStates()).thenReturn(Flux.empty());
        when(connection.getGuildId()).thenReturn(guild);
        when(connection.getChannelId()).thenReturn(Mono.just(room));
        when(connection.stateEvents()).thenReturn(Flux.never());
        when(connection.disconnect()).thenReturn(Mono.empty());

        var voice = new GuildVoiceService(new YoutubeSourceOptions());
        var service = new VoiceConnectionService(voice, new YoutubeSearchQueryService(), client);
        var clock = VirtualTimeScheduler.getOrSet();
        try {
            service.getNewOrExistingConnection(channel, Mono.empty()).block();
            events.tryEmitNext(change(room, false));
            clock.advanceTimeBy(Duration.ofSeconds(5));
            events.tryEmitNext(change(room, true));
            clock.advanceTimeBy(Duration.ofSeconds(4));
            events.tryEmitNext(change(room, false));
            clock.advanceTimeBy(Duration.ofSeconds(9));
            verify(connection, never()).disconnect();
            clock.advanceTimeBy(Duration.ofSeconds(1));
            verify(connection).disconnect();
        } finally {
            VirtualTimeScheduler.reset();
            voice.removeGuildVoiceSupport(guild);
        }
    }

    private VoiceStateUpdateEvent change(Snowflake room, boolean joining) {
        var event = mock(VoiceStateUpdateEvent.class);
        var before = mock(VoiceState.class);
        var after = mock(VoiceState.class);
        when(before.getChannelId()).thenReturn(Optional.of(room));
        when(after.getChannelId()).thenReturn(joining ? Optional.of(room) : Optional.empty());
        when(after.getUser()).thenReturn(Mono.just(mock(User.class)));
        when(event.getCurrent()).thenReturn(after);
        when(event.getOld()).thenReturn(joining ? Optional.empty() : Optional.of(before));
        when(event.isJoinEvent()).thenReturn(joining);
        when(event.isLeaveEvent()).thenReturn(!joining);
        return event;
    }
}
