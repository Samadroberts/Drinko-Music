package org.drinko.service;

import discord4j.common.util.Snowflake;
import discord4j.core.GatewayDiscordClient;
import discord4j.core.event.domain.VoiceStateUpdateEvent;
import discord4j.core.object.VoiceState;
import discord4j.core.object.entity.User;
import discord4j.core.object.entity.channel.AudioChannel;
import discord4j.core.object.entity.channel.MessageChannel;
import discord4j.core.spec.AudioChannelJoinSpec;
import discord4j.core.spec.MessageCreateSpec;
import discord4j.voice.VoiceConnection;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

@Slf4j
@Service
@RequiredArgsConstructor
public class VoiceConnectionService {
    private static final Duration GRACE = Duration.ofSeconds(10);
    private final GuildVoiceService guildVoiceService;
    private final YoutubeSearchQueryService youtubeSearchQueryService;
    private final GatewayDiscordClient gatewayDiscordClient;
    private final ConcurrentMap<Snowflake, Mono<VoiceConnection>> joining = new ConcurrentHashMap<>();

    public Mono<VoiceConnection> getNewOrExistingConnection(AudioChannel channel, Mono<MessageChannel> messages) {
        Snowflake guild = channel.getGuildId();
        return channel.getClient().getVoiceConnectionRegistry().getVoiceConnection(guild)
                .switchIfEmpty(Mono.defer(() -> joining.computeIfAbsent(guild, id ->
                        Mono.defer(() -> channel.join(AudioChannelJoinSpec.builder()
                                        .provider(guildVoiceService.getGuildVoiceSupport(id).getAudioProvider()).build()))
                                .doOnNext(connection -> monitor(connection, messages))
                                .doOnError(error -> handleDisconnect(id))
                                .doFinally(signal -> joining.remove(id))
                                .cache())));
    }

    private void monitor(VoiceConnection connection, Mono<MessageChannel> messages) {
        Snowflake guild = connection.getGuildId();
        AtomicLong deadline = new AtomicLong();
        Mono<Boolean> disconnected = connection.stateEvents()
                .filter(state -> state == VoiceConnection.State.DISCONNECTED)
                .next().map(state -> false).defaultIfEmpty(false);

        // Cancel the pending occupancy lookup as well as its timer on membership changes.
        Mono<Boolean> alone = gatewayDiscordClient.getEventDispatcher().on(VoiceStateUpdateEvent.class)
                .filter(event -> event.isJoinEvent() || event.isMoveEvent() || event.isLeaveEvent())
                .filterWhen(event -> connection.getChannelId()
                        .map(id -> event.getOld().flatMap(VoiceState::getChannelId).filter(id::equals).isPresent()
                                || event.getCurrent().getChannelId().filter(id::equals).isPresent())
                        .onErrorReturn(true))
                .map(event -> resetsTimer(event.getCurrent()))
                .startWith(Mono.just(true))
                .switchMap(reset -> {
                    long now = System.nanoTime();
                    return reset.flatMap(restart -> {
                        if (restart) deadline.set(now + GRACE.toNanos());
                        long remaining = Math.max(0, deadline.get() - System.nanoTime());
                        return Mono.delay(Duration.ofNanos(remaining)).then(isEmpty(connection));
                    });
                })
                .filter(Boolean::booleanValue).next();

        Mono.firstWithSignal(disconnected, alone)
                .flatMap(expired -> expired ? connection.disconnect()
                        .retryWhen(Retry.backoff(3, Duration.ofSeconds(1)))
                        .thenReturn(true) : Mono.just(false))
                .doOnSuccess(ignore -> handleDisconnect(guild))
                .filter(Boolean::booleanValue)
                .flatMap(ignore -> messages.flatMap(channel -> channel.createMessage(MessageCreateSpec.builder().content(
                        "Everyone left voice. I disconnected and cleared the queue.").build())))
                .subscribe(ignore -> {}, error -> log.warn("Voice cleanup or notification failed for {}", guild, error));
    }

    private Mono<Boolean> resetsTimer(VoiceState state) {
        if (state.getUserId() != null && state.getUserId().equals(gatewayDiscordClient.getSelfId())) {
            return Mono.just(true);
        }
        return state.getUser().map(user -> !user.isBot()).timeout(Duration.ofSeconds(2))
                .defaultIfEmpty(true).onErrorReturn(true);
    }

    private Mono<Boolean> isEmpty(VoiceConnection connection) {
        return Mono.defer(connection::getChannelId)
                .flatMap(gatewayDiscordClient::getChannelById)
                .ofType(AudioChannel.class)
                .flatMap(channel -> channel.getVoiceStates()
                        .flatMap(state -> state.getUser().switchIfEmpty(Mono.error(
                                new IllegalStateException("Missing voice member"))))
                        .all(User::isBot))
                .timeout(Duration.ofSeconds(5))
                .retryWhen(Retry.fixedDelay(Long.MAX_VALUE, Duration.ofSeconds(2)));
    }

    public void handleDisconnect(Snowflake guildId) {
        guildVoiceService.removeGuildVoiceSupport(guildId);
        youtubeSearchQueryService.disconnectedFromGuild(guildId);
    }
}
