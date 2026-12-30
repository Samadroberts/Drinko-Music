package org.drinko.service;

import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import discord4j.common.util.Snowflake;
import lombok.EqualsAndHashCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Function;

@Service
public class YoutubeSearchQueryService {
    private final ConcurrentMap<GuildCustomIdKey, AudioTrack> youtubeIdGuildMap = new ConcurrentHashMap<>();

    public void addSearchResults(Snowflake guildId, Function<AudioTrack, String> audioTrackId, List<AudioTrack> trackList) {
        for (AudioTrack audioTrack : trackList) {
            final GuildCustomIdKey key = new GuildCustomIdKey(guildId, audioTrackId.apply(audioTrack));
            if (!youtubeIdGuildMap.containsKey(key)) {
                youtubeIdGuildMap.put(key, audioTrack);
            }
        }
    }

    public AudioTrack getAudioTrackForCustomIdAndGuildId(Snowflake guildId, String customId) {
        final GuildCustomIdKey key = new GuildCustomIdKey(guildId, customId);
        AudioTrack track = youtubeIdGuildMap.get(key);
        return track == null ? null : track.makeClone();
    }

    public void disconnectedFromGuild(Snowflake guildId) {
        youtubeIdGuildMap.keySet().removeIf(key -> guildId.equals(key.guildId));
    }

    @RequiredArgsConstructor
    @EqualsAndHashCode
    private static final class GuildCustomIdKey {
        private final Snowflake guildId;
        private final String customId;
    }
}
