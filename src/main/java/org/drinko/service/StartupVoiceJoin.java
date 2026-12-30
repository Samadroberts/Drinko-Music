package org.drinko.service;

import discord4j.common.util.Snowflake;
import discord4j.core.GatewayDiscordClient;
import discord4j.core.object.entity.channel.AudioChannel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;

@Component
@ConditionalOnProperty(name = "DISCORD_VOICE_CHANNEL_ID")
@RequiredArgsConstructor
@Slf4j
public class StartupVoiceJoin implements ApplicationRunner {
    private final GatewayDiscordClient client;
    private final VoiceConnectionService voice;
    private final ServerAvailability server;
    @Value("${DISCORD_VOICE_CHANNEL_ID}")
    private String channel;
    @Value("${DISCORD_GUILD_ID}")
    private String guild;

    @Override
    public void run(ApplicationArguments args) {
        server.ready().then(Mono.defer(() -> client.getChannelById(Snowflake.of(channel))
                .ofType(AudioChannel.class)
                .filter(room -> room.getGuildId().equals(Snowflake.of(guild)))
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Expected a voice channel in the configured server")))
                .flatMap(room -> voice.getNewOrExistingConnection(room, Mono.empty()))
                .timeout(Duration.ofSeconds(30))))
                .subscribe(connection -> log.info("Joined voice channel {}", channel),
                        error -> log.warn("Unable to join {}. Use /play from voice.", channel, error));
    }
}
