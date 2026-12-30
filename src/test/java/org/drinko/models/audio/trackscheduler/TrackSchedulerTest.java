package org.drinko.models.audio.trackscheduler;

import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import com.sedmelluq.discord.lavaplayer.track.AudioTrackInfo;
import com.sedmelluq.discord.lavaplayer.track.BaseAudioTrack;
import com.sedmelluq.discord.lavaplayer.track.playback.LocalAudioTrackExecutor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class TrackSchedulerTest {
    private final DefaultAudioPlayerManager manager = new DefaultAudioPlayerManager();
    private final TrackScheduler scheduler = new TrackScheduler(manager.createPlayer());
    private final AtomicInteger failures = new AtomicInteger();

    private class Track extends BaseAudioTrack {
        Track(String name) {
            super(new AudioTrackInfo(name, "test", 60000, "same-id", false, "test"));
        }

        @Override
        public void process(LocalAudioTrackExecutor executor) throws Exception {
            if (getInfo().title.equals("bad")) {
                failures.incrementAndGet();
                throw new FriendlyException("Test failure", FriendlyException.Severity.COMMON, null);
            }
            Thread.sleep(Long.MAX_VALUE);
        }

        @Override
        protected AudioTrack makeShallowClone() {
            return new Track(getInfo().title);
        }
    }

    @AfterEach
    void close() {
        scheduler.close();
        manager.shutdown();
    }

    private void add(String... titles) {
        for (String title : titles) scheduler.queue(new Track(title));
    }

    private List<String> songs() {
        return scheduler.getTrackOrderMap().values().stream().map(info -> info.title).toList();
    }

    @Test
    void removeKeepsPrefixOrder() {
        add("a", "b", "c", "d", "e", "f");
        scheduler.removeTrack(4);
        assertThat(songs()).containsExactly("a", "b", "c", "d", "f");
    }

    @Test
    void shuffleKeepsAddsAndRemovesExactOccurrenceEvenWithDuplicateIds() {
        add("a");
        scheduler.enableShuffle();
        add("b", "c", "d");
        String removed = songs().get(2);
        scheduler.removeTrack(2);
        scheduler.disableShuffle();
        assertThat(songs()).containsExactlyElementsOf(List.of("a", "b", "c", "d").stream()
                .filter(title -> !title.equals(removed)).toList());
    }

    @Test
    void unshuffleResumesAfterCurrent() {
        add("a", "b", "c", "d");
        var original = songs();
        scheduler.enableShuffle();
        scheduler.skip(2);
        int position = original.indexOf(songs().getFirst());
        scheduler.disableShuffle();
        assertThat(songs()).isEqualTo(original.subList(position, original.size()));
    }

    @Test
    void pauseDoesNotCarryToNewTrack() {
        add("a", "b");
        scheduler.pause();
        scheduler.skip(1);
        assertThat(scheduler.isPaused()).isFalse();
        scheduler.pause();
        scheduler.stopCurrentSongAndClearQueue();
        add("c");
        assertThat(scheduler.isPaused()).isFalse();
        assertThat(songs()).containsExactly("c");
    }

    @Test
    void fiveRetriesThenAdvanceEvenOnRepeatOne() {
        scheduler.enableRepeatOne();
        add("bad", "good");
        await().atMost(10, SECONDS).untilAsserted(() -> assertThat(songs()).containsExactly("good"));
        assertThat(failures.get()).isEqualTo(6);
    }

    @Test
    void clearCancelsPendingRetry() throws Exception {
        add("bad");
        await().atMost(2, SECONDS).until(() -> failures.get() > 0);
        scheduler.stopCurrentSongAndClearQueue();
        add("new");
        Thread.sleep(600);
        assertThat(scheduler.audioPlayer.getPlayingTrack().getInfo().title).isEqualTo("new");
    }
}
