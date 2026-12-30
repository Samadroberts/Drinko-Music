package org.drinko.models.audio.trackscheduler;

import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Accessed under the scheduler lock. Each entry represents one enqueue, even for duplicate songs. */
final class AudioTrackQueue {
    private static final class Entry {
        final AudioTrack track;
        Entry(AudioTrack track) { this.track = track; }
    }

    private final LinkedList<Entry> pending = new LinkedList<>();
    private List<Entry> original;
    private Entry current;
    private RepeatMode repeatMode = RepeatMode.NONE;

    void addToQueue(AudioTrack track) {
        Entry entry = new Entry(track);
        if (isShuffled()) {
            original.add(entry);
            pending.add(ThreadLocalRandom.current().nextInt(pending.size() + 1), entry);
        } else {
            pending.add(entry);
        }
    }

    AudioTrack advance(long count, boolean cycle) {
        if (cycle && current != null) {
            pending.addFirst(current);
            Collections.rotate(pending, (int) -(count % pending.size()));
        } else {
            while (count-- > 1 && !pending.isEmpty()) {
                pending.removeFirst();
            }
        }
        current = pending.poll();
        return current == null ? null : current.track.makeClone();
    }

    void remove(int index) {
        Entry removed = index == 0 ? current : pending.remove(index - 1);
        if (isShuffled()) original.remove(removed);
        if (index == 0) current = null;
    }

    int size() { return pending.size(); }

    List<AudioTrack> getQueue() {
        return pending.stream().map(entry -> entry.track).toList();
    }

    void clearQueue() {
        current = null;
        pending.clear();
        if (isShuffled()) original.clear();
    }

    RepeatMode getRepeatMode() {
        return isShuffled() && repeatMode != RepeatMode.ONE ? RepeatMode.ALL : repeatMode;
    }

    void setRepeatMode(RepeatMode mode) { repeatMode = mode; }
    boolean isShuffled() { return original != null; }

    void enableShuffle() {
        if (isShuffled()) return;
        original = new ArrayList<>();
        if (current != null) original.add(current);
        original.addAll(pending);
        Collections.shuffle(pending);
    }

    void disableShuffle() {
        if (!isShuffled()) return;
        int next = original.indexOf(current) + 1;
        pending.clear();
        pending.addAll(original.subList(next, original.size()));
        if (repeatMode == RepeatMode.ALL && next > 0) {
            pending.addAll(original.subList(0, next - 1));
        }
        original = null;
    }
}
