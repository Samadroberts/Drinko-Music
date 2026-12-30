package org.drinko.models.audio.trackscheduler;

import com.sedmelluq.discord.lavaplayer.player.AudioPlayer;
import com.sedmelluq.discord.lavaplayer.player.event.AudioEventAdapter;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import com.sedmelluq.discord.lavaplayer.track.AudioTrackEndReason;
import com.sedmelluq.discord.lavaplayer.track.AudioTrackInfo;
import reactor.core.Disposable;
import reactor.core.scheduler.Schedulers;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class TrackScheduler extends AudioEventAdapter {
    private static final int MAX_RETRIES = 5;
    final AudioTrackQueue audioTrackQueue = new AudioTrackQueue();
    final AudioPlayer audioPlayer;
    private AudioTrack current;
    private Disposable retry;
    private int retries;
    private volatile AudioTrack failed;
    private boolean closed;

    public TrackScheduler(AudioPlayer audioPlayer) {
        this.audioPlayer = audioPlayer;
        audioPlayer.addListener(this);
    }

    // LavaPlayer invokes listeners under its own lock. Return before taking the scheduler lock.
    @Override
    public void onTrackException(AudioPlayer player, AudioTrack track, FriendlyException exception) {
        failed = track;
        Schedulers.parallel().schedule(() -> finish(track, true));
    }

    @Override
    public void onTrackEnd(AudioPlayer player, AudioTrack track, AudioTrackEndReason reason) {
        if (reason == AudioTrackEndReason.FINISHED || reason == AudioTrackEndReason.LOAD_FAILED) {
            boolean error = reason == AudioTrackEndReason.LOAD_FAILED || failed == track;
            Schedulers.parallel().schedule(() -> finish(track, error));
        }
    }

    private synchronized void finish(AudioTrack track, boolean error) {
        if (current != track || retry != null) return;
        if (error) {
            if (retries < MAX_RETRIES) {
                retries++;
                retry = Schedulers.parallel().schedule(() -> retry(track), retries * 250L, TimeUnit.MILLISECONDS);
                return;
            }
            audioTrackQueue.remove(0);
        } else if (getRepeatMode() == RepeatMode.ONE) {
            start(track.makeClone());
            return;
        }
        start(audioTrackQueue.advance(1, !error && getRepeatMode() == RepeatMode.ALL));
    }

    private synchronized void retry(AudioTrack track) {
        if (current != track) return;
        retry = null;
        current = track.makeClone();
        audioPlayer.playTrack(current);
    }

    @Override
    public void onTrackStuck(AudioPlayer player, AudioTrack track, long thresholdMs) {
        Schedulers.parallel().schedule(() -> discardStuck(track));
    }

    @Override
    public void onTrackStuck(AudioPlayer player, AudioTrack track, long thresholdMs, StackTraceElement[] trace) {
        onTrackStuck(player, track, thresholdMs);
    }

    private synchronized void discardStuck(AudioTrack track) {
        if (current == track) removeTrack(0);
    }

    private void start(AudioTrack track) {
        if (retry != null) retry.dispose();
        retry = null;
        retries = 0;
        failed = null;
        current = track;
        if (track == null) audioPlayer.stopTrack();
        else audioPlayer.playTrack(track);
        audioPlayer.setPaused(false);
    }

    public synchronized TrackQueueResult queue(AudioTrack track) {
        if (closed || track == null) return TrackQueueResult.FAILED;
        audioTrackQueue.addToQueue(track);
        if (current != null) return TrackQueueResult.QUEUED;
        start(audioTrackQueue.advance(1, false));
        return TrackQueueResult.PLAYING_NOW;
    }

    public synchronized SkipResult skip(long count) {
        if (count < 1) return SkipResult.invalid("Number to skip must be greater than 0");
        if (current == null) return SkipResult.empty("The queue is empty!");
        boolean cycle = getRepeatMode() == RepeatMode.ALL || isShuffled();
        if (!cycle) count = Math.min(count, audioTrackQueue.size() + 1L);
        start(audioTrackQueue.advance(count, cycle));
        return SkipResult.success(count);
    }

    public synchronized RemoveResult removeTrack(long index) {
        if (current == null) return RemoveResult.empty("The queue is empty!");
        if (index < 0 || index > audioTrackQueue.size()) {
            return RemoveResult.invalid("Use 0 for the current track or an index from /list.");
        }
        audioTrackQueue.remove((int) index);
        if (index == 0) start(audioTrackQueue.advance(1, false));
        return RemoveResult.success();
    }

    public synchronized void stopCurrentSongAndClearQueue() {
        audioTrackQueue.clearQueue();
        start(null);
    }

    public synchronized void close() {
        closed = true;
        stopCurrentSongAndClearQueue();
        audioPlayer.removeListener(this);
        audioPlayer.destroy();
    }

    public synchronized void enableRepeatAll() { audioTrackQueue.setRepeatMode(RepeatMode.ALL); }
    public synchronized void enableRepeatOne() { audioTrackQueue.setRepeatMode(RepeatMode.ONE); }
    public synchronized void disableRepeat() { audioTrackQueue.setRepeatMode(RepeatMode.NONE); }
    public synchronized RepeatMode getRepeatMode() { return audioTrackQueue.getRepeatMode(); }
    public synchronized boolean isShuffled() { return audioTrackQueue.isShuffled(); }
    public synchronized void enableShuffle() { audioTrackQueue.enableShuffle(); }
    public synchronized void disableShuffle() { audioTrackQueue.disableShuffle(); }
    public synchronized boolean isNoTrackPlayingAndQueueEmpty() { return current == null && audioTrackQueue.size() == 0; }
    public synchronized boolean isTrackPlaying() { return current != null; }
    public synchronized boolean isPaused() { return audioPlayer.isPaused(); }

    public synchronized boolean pause() {
        if (current == null) return false;
        audioPlayer.setPaused(true);
        return isPaused();
    }

    public synchronized boolean resume() {
        audioPlayer.setPaused(false);
        return !isPaused();
    }

    public synchronized Map<Integer, AudioTrackInfo> getTrackOrderMap() {
        Map<Integer, AudioTrackInfo> tracks = new LinkedHashMap<>();
        if (current != null) tracks.put(1, current.getInfo());
        for (AudioTrack track : audioTrackQueue.getQueue()) {
            tracks.put(tracks.size() + 1, track.getInfo());
        }
        return tracks;
    }
}
