package app.pixroost.desktop.video;

import app.pixroost.desktop.video.mp4.Mp4Profile;
import app.pixroost.sources.folder.data.FolderVideo;
import java.io.IOException;
import java.util.concurrent.*;
import static app.pixroost.desktop.video.worker.VideoWire.*;

/**
 * Scoped to one FolderMediaSource.withVideo block. Commands never start sound without play().
 * A playback interval owns a worker, two independent readers and a PCM line. Stop is irrevocable.
 */
public final class DesktopVideo implements AutoCloseable {
    public enum State { PAUSED, STARTING, PLAYING, ENDED, FAILED, CLOSED }
    public record Snapshot(State state, long positionMs, long durationMs, long frames) {}
    public record Frame(int width, int height, int pitch, byte[] bgra) {}

    private final java.util.function.LongSupplier nanos;
    private final FolderVideo source;
    private final Mp4Profile profile;
    private final DecoderFactory decoder;
    private final AudioDevice.Factory audio;
    private final ScheduledExecutorService checks = Executors.newScheduledThreadPool(2,
            Thread.ofPlatform().daemon().name("video-watch-", 0).factory());
    // Retain only the last pending seek while a previous interval is releasing its process.
    private final ExecutorService intervals = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(1), Thread.ofPlatform().daemon().name("video-control").factory(),
            new ThreadPoolExecutor.DiscardOldestPolicy());
    private final CountDownLatch released = new CountDownLatch(1);
    private volatile Long validationStarted;
    private Interval current;
    private State state = State.PAUSED;
    private long position;
    private long frames;
    private byte[] picture;
    private boolean accessLost;
    private long openingFrame = -1;

    synchronized boolean accessLost() { return accessLost; }

    public static boolean available() { return DecoderInstallation.forDistribution().isPresent(); }

    public static DesktopVideo open(FolderVideo source) throws IOException {
        return new DesktopVideo(source, DecoderInstallation.forDistribution().orElseThrow(
                () -> new UnsupportedOperationException("No approved decoder")), SoundLine::new);
    }

    DesktopVideo(FolderVideo source, DecoderFactory decoder, AudioDevice.Factory audio) throws IOException {
        this(source, decoder, audio, System::nanoTime);
    }

    DesktopVideo(FolderVideo source, DecoderFactory decoder, AudioDevice.Factory audio,
                 java.util.function.LongSupplier nanos) throws IOException {
        this.nanos = nanos;
        this.source = source;
        this.decoder = decoder;
        this.audio = audio;
        profile = Mp4Profile.inspect(source);
        checks.scheduleWithFixedDelay(this::checkAccess, 0, 250, TimeUnit.MILLISECONDS);
        // validate() can wait for an in-flight read. Its own timeout must run independently.
        checks.scheduleWithFixedDelay(this::checkTimeout, 250, 250, TimeUnit.MILLISECONDS);
    }

    public synchronized Snapshot snapshot() {
        return new Snapshot(state, position, profile.durationMs(), frames);
    }

    public synchronized Frame frame() {
        return picture == null ? null : new Frame(profile.width(), profile.height(), pitch(), picture.clone());
    }

    private int pitch() { return (profile.width() * 4 + 31) & ~31; }

    public synchronized void play() {
        if (state == State.ENDED) position = 0;
        if (state == State.PAUSED || state == State.ENDED) start(false);
    }

    /** Read one verified frame for the initial position or a paused seek. Never open an audio device. */
    public synchronized void preview() {
        if (state == State.PAUSED && picture == null) start(true);
    }

    private void start(boolean preview) {
        current = new Interval(position, preview);
        state = State.STARTING;
        intervals.execute(current);
    }

    public void pause() {
        Interval old;
        synchronized (this) {
            if (current == null || current.preview) return;
            old = current;
            current = null;
            state = State.PAUSED;
        }
        old.stop();
    }

    /** Commit only the final position of a scrub gesture. Seek replaces all buffered data. */
    public void seek(long ms) {
        Interval old;
        synchronized (this) {
            if (terminal()) return;
            old = current;
            current = null;
            picture = null;
            position = Math.clamp(ms, 0, profile.lastFrameMs());
            state = State.PAUSED;
        }
        if (old != null) {
            old.stop();
            synchronized (this) {
                if (state == State.PAUSED && !old.preview) start(false);
            }
        }
    }

    private boolean terminal() { return state == State.CLOSED || state == State.FAILED; }

    private void checkAccess() {
        validationStarted = nanos.getAsLong();
        try {
            source.validate();
        } catch (Exception failure) {
            terminate(null, State.FAILED, true);
        } finally {
            validationStarted = null;
        }
    }

    private void checkTimeout() {
        // A paused session retains its last image. An inconclusive check must revoke it even if
        // a stopped interval still holds the read monitor and no new playback interval exists.
        Long started = validationStarted;
        if (started != null && nanos.getAsLong() - started > TimeUnit.SECONDS.toNanos(15)) {
            terminate(null, State.FAILED);
            return;
        }
        Interval interval;
        synchronized (this) { interval = current; }
        if (interval != null && interval.stalled()) terminate(interval, State.FAILED);
    }

    private void terminate(Interval expected, State result) {
        terminate(expected, result, false);
    }

    private void terminate(Interval expected, State result, boolean lost) {
        Interval old;
        synchronized (this) {
            if (terminal()) {
                // Source cancellation can close a pending read just before the owner explicitly closes us.
                if (result == State.CLOSED) state = State.CLOSED;
                return;
            }
            if (expected != null && current != expected) return;
            accessLost = lost;
            state = result;
            old = current;
            picture = null;
            current = null;
        }
        try {
            checks.shutdown();
            intervals.shutdownNow();
            try { source.close(); }
            finally { if (old != null) old.stop(); }
        } finally { released.countDown(); }
    }

    @Override public void close() {
        terminate(null, State.CLOSED);
        // An error may already have published FAILED while another thread is still releasing the
        // process. Wait outside the session monitor, including any interrupted verification/launch.
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        boolean interrupted = false;
        try {
            while (System.nanoTime() < until) {
                try {
                    if (released.await(until - System.nanoTime(), TimeUnit.NANOSECONDS) &&
                            intervals.awaitTermination(until - System.nanoTime(), TimeUnit.NANOSECONDS)) return;
                } catch (InterruptedException retry) {
                    interrupted = true;
                }
            }
            synchronized (this) { state = State.FAILED; }
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private final class Interval implements Runnable {
        private final long offset;
        private final boolean preview;
        private volatile boolean stopped;
        private Thread starting;
        private volatile DecoderProcess process;
        private volatile PcmOutput pcm;
        private final PlaybackProgress timer = new PlaybackProgress(nanos.getAsLong());
        private volatile boolean receivedFrame;
        private long firstDelivery;
        private long firstVisible;

        Interval(long offset, boolean preview) {
            this.offset = offset;
            this.preview = preview;
        }

        boolean stalled() {
            return timer.stalled(nanos.getAsLong()) ||
                    (pcm != null && pcm.stalled());
        }

        public void run() {
            try {
                if (stopped) return;
                source.validate();
                if (!preview && profile.audio()) {
                    synchronized (this) {
                        if (stopped) return;
                        pcm = new PcmOutput(audio, () -> terminate(this, State.FAILED));
                    }
                    pcm.awaitReady();
                }
                synchronized (this) {
                    if (stopped) return;
                    starting = Thread.currentThread();
                }
                DecoderProcess launched;
                try {
                    launched = decoder.open(profile, source.getSize(), offset);
                } finally {
                    synchronized (this) { starting = null; }
                }
                synchronized (this) {
                    if (stopped) {
                        launched.close();
                        return;
                    }
                    process = launched;
                }
                var video = Thread.ofPlatform().daemon().name("video-frames").start(this::readFrames);
                new DecoderChannel(source, launched).receive(this::progress, this::samples);
                video.join(2000);
                if (video.isAlive() || !receivedFrame) throw new IOException("Incomplete frame stream");
                var output = pcm;
                if (output != null) output.finish();
                synchronized (DesktopVideo.this) {
                    if (current != this) return;
                    state = State.ENDED;
                    position = profile.durationMs();
                    current = null;
                }
            } catch (Exception | LinkageError error) {
                terminate(this, State.FAILED, error instanceof java.nio.file.NoSuchFileException ||
                        error instanceof java.nio.file.AccessDeniedException);
            } finally { stop(); }
        }

        private void progress(long ms) {
            synchronized (DesktopVideo.this) {
                if (current == this && !preview && !useDisplayClock()) {
                    position = Math.clamp(ms, offset, profile.durationMs());
                    timer.record(position, nanos.getAsLong());
                }
            }
        }

        private synchronized void samples(byte[] data, long due) throws IOException {
            if (stopped || preview) return;
            if (pcm == null) throw new IOException("Unexpected audio");
            pcm.enqueue(data, due);
        }

        // VLC 3 may display the initial picture repeatedly during a nonzero start-time seek.
        // Compare only to the zero-position preview. This is a visual hint, never a trust check.
        private boolean preroll(byte[] bytes, long now) {
            if (receivedFrame || (offset == 0 && !preview)) return false;
            var checksum = new java.util.zip.CRC32C();
            checksum.update(bytes);
            if (offset == 0) {
                openingFrame = checksum.getValue();
                return false;
            }
            if (openingFrame != checksum.getValue()) return false;
            if (firstDelivery == 0) firstDelivery = now;
            // Do not wait indefinitely on a static scene.
            return now - firstDelivery < TimeUnit.MILLISECONDS.toNanos(1500);
        }

        private boolean useDisplayClock() {
            return !profile.audio() && offset > 0 && openingFrame != -1;
        }

        private void readFrames() {
            try {
                var in = new java.io.DataInputStream(process.frames());
                byte[] next = new byte[pitch() * profile.height()];
                while (!stopped) {
                    int first = in.read();
                    if (first < 0) {
                        if (receivedFrame || firstDelivery == 0 || stopped) return;
                        // A static scene can reach EOF before the bounded wait expires.
                    } else {
                        int header = first << 24 | in.readUnsignedByte() << 16 | in.readUnsignedShort();
                        if (header != FRAME) throw new IOException("Invalid video stream");
                        in.readFully(next);
                    }
                    synchronized (DesktopVideo.this) {
                        if (current != this) return;
                        long now = nanos.getAsLong();
                        if (first >= 0 && preroll(next, now)) continue;
                        if (!receivedFrame) firstVisible = now;
                        if (!preview && useDisplayClock()) {
                            position = Math.min(profile.durationMs(), offset + TimeUnit.NANOSECONDS.toMillis(now - firstVisible));
                            timer.record(position, now);
                        }
                        var previous = picture;
                        picture = next;
                        frames++;
                        state = preview ? State.PAUSED : State.PLAYING;
                        receivedFrame = true;
                        if (preview) current = null;
                        next = previous;
                    }
                    if (preview) {
                        stop();
                        return;
                    }
                    if (next == null) next = new byte[pitch() * profile.height()];
                }
            } catch (Exception failure) { terminate(this, State.FAILED); }
        }

        synchronized void stop() {
            // A concurrent EOF/close must wait for the owner of the process handle to finish teardown.
            if (stopped) return;
            stopped = true;
            if (starting != null) starting.interrupt();
            // Never let an unresponsive driver delay termination of the sandbox.
            if (pcm != null) pcm.close();
            if (process != null) process.close();
        }
    }
}
