package org.drinko.service;

import dev.lavalink.youtube.YoutubeSourceOptions;
import discord4j.common.util.Snowflake;
import lombok.RequiredArgsConstructor;
import org.drinko.models.audio.GuildVoiceSupport;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class GuildVoiceService {
    private final Map<Snowflake, GuildVoiceSupport> voiceGuildMap = new ConcurrentHashMap<>();
    private final YoutubeSourceOptions youtubeSourceOptions;

    public GuildVoiceSupport getGuildVoiceSupport(Snowflake guildId) {
        return voiceGuildMap.computeIfAbsent(guildId, id -> new GuildVoiceSupport(id, youtubeSourceOptions));
    }

    public void removeGuildVoiceSupport(Snowflake guildId) {
        GuildVoiceSupport support = voiceGuildMap.remove(guildId);
        if (support != null) {
            support.getTrackScheduler().close();
            support.getAudioPlayerManager().shutdown();
        }
    }
}
