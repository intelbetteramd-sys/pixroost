package app.pixroost.desktop.video;

import java.util.concurrent.TimeUnit;

/** Receiving a heartbeat is not evidence that the decode clock is advancing. */
final class PlaybackProgress {
    private volatile long tick;
    private long position = -1;
    PlaybackProgress(long now) { tick = now; }

    void record(long value, long now) {
        if (value > position) {
            tick = now;
            position = value;
        }
    }

    boolean stalled(long now) { return now - tick > TimeUnit.SECONDS.toNanos(15); }
}
