import java.util.*;
import javax.sound.sampled.*;

// All markers are detected before muting. Only zero-filled stereo samples can reach the system device.
final class AudioSink implements AutoCloseable {
    private static final int RATE = 48000;
    private static final long MILLION = 1_000_000;
    private static final int LIMIT = 80;
    private final SourceDataLine line;
    private final Thread worker;
    private final Deque<Packet> pending = new ArrayDeque<>();
    private final Deque<Long> submitted = new ArrayDeque<>();
    private final List<Hit> hits = new ArrayList<>();
    private long pausedAt;
    private long sent;
    private int peak, skipped;
    private int epoch;
    private boolean closed;
    private boolean wasHigh;
    private Throwable error;

    private record Packet(int count, long due, int onset) {}
    private final Deque<Integer> pendingIds = new ArrayDeque<>();
    private final List<Integer> ids = new ArrayList<>();
    private int inPulse;
    private long rightSum;
    synchronized List<Integer> ids() { return List.copyOf(ids); }
    record Hit(int epoch, long time) {}

    AudioSink(boolean hardware) throws LineUnavailableException {
        if (hardware) {
            var format = new AudioFormat(RATE, 16, 2, true, false);
            line = AudioSystem.getSourceDataLine(format);
            line.open(format, RATE / 10 * 4);
            line.start();
        } else line = null;
        worker = Thread.ofPlatform().daemon().name("silent-output").start(this::run);
    }

    synchronized void enqueue(byte[] audio, long due) {
        if (closed || pending.size() >= LIMIT) throw new IllegalStateException("PCM queue overflow");
        int onset = -1;
        for (int i = 0; i < audio.length; i += 4) {
            int sample = (short)((audio[i] & 255) | audio[i + 1] << 8);
            boolean high = Math.abs(sample) > 1600;
            if (high && !wasHigh) {
                if (onset >= 0) throw new IllegalStateException("Split audio marker");
                onset = i / 4;
                inPulse = 0;
                rightSum = 0;
            }
            if (high) {
                // Decode the ID from the right-channel plateau, away from the AAC transient.
                if (inPulse >= 240 && inPulse < 720) rightSum += (short)((audio[i + 2] & 255) | audio[i + 3] << 8);
                if (++inPulse == 720) pendingIds.add((int)Math.round(rightSum * 20.0 / (480 * 32768)) - 1);
            }
            wasHigh = high;
        }
        pending.addLast(new Packet(audio.length / 4, due, onset));
        peak = Math.max(peak, pending.size());
        notifyAll();
    }

    synchronized void pause() {
        if (pausedAt != 0) return;
        pausedAt = System.nanoTime();
        if (line != null) line.stop();
    }

    synchronized void resume() {
        if (pausedAt == 0) return;
        long shift = System.nanoTime() - pausedAt;
        for (int i = pending.size(); i > 0; i--) {
            Packet p = pending.removeFirst();
            pending.addLast(new Packet(p.count, p.due + shift, p.onset));
        }
        pausedAt = 0;
        if (line != null) line.start();
        notifyAll();
    }

    synchronized void flush() {
        pending.clear();
        submitted.clear();
        pendingIds.clear();
        wasHigh = false;
        epoch++;
        if (line != null) {
            line.stop();
            line.flush();
            sent = line.getLongFramePosition();
            if (pausedAt == 0 && !closed) line.start();
        }
    }

    private void run() {
        try {
            synchronized (this) {
                while (!closed) {
                    if (pausedAt == 0) pump();
                    wait(2);
                }
            }
        } catch (Throwable problem) {
            synchronized (this) { error = problem; }
        }
    }

    private void pump() {
        long now = System.nanoTime();
        long played = line == null ? 0 : line.getLongFramePosition();
        while (!submitted.isEmpty() && submitted.getFirst() <= played) {
            long mark = submitted.removeFirst();
            ids.add(pendingIds.removeFirst());
            hits.add(new Hit(epoch, now - (played - mark) * 1_000_000_000L / RATE));
        }
        Packet next = pending.peekFirst();
        if (next == null) return;
        long lead = line == null ? 0 : 35 * MILLION;
        if (now + lead < next.due) return;
        if (line == null) {
            if (next.onset >= 0) {
                if (now < next.due + next.onset * 1_000_000_000L / RATE) return;
                ids.add(pendingIds.removeFirst());
                hits.add(new Hit(epoch, now));
            }
        } else {
            // An underrun must not shift all subsequent audio. The line's frame counter stops in a gap.
            long queued = Math.max(0, sent - played);
            long late = now - next.due + queued * 1_000_000_000L / RATE;
            int trim = late > 20 * MILLION ? (int)Math.min(next.count, late * RATE / 1_000_000_000L) : 0;
            int bytes = (next.count - trim) * 4;
            if (line.available() < bytes) return;
            if (next.onset >= 0) {
                if (trim > next.onset) throw new IllegalStateException("Late marker");
                submitted.addLast(sent + next.onset - trim);
            }
            if (bytes > 0 && line.write(new byte[bytes], 0, bytes) != bytes)
                throw new IllegalStateException("Partial PCM write");
            sent += next.count - trim;
            skipped += trim;
        }
        pending.removeFirst();
    }

    synchronized List<Hit> hits() { return List.copyOf(hits); }

    public void close() throws InterruptedException {
        synchronized (this) {
            closed = true;
            flush();
            notifyAll();
        }
        worker.join(2000);
        if (line != null) line.close();
        if (worker.isAlive() || error != null) throw new IllegalStateException("Audio worker failed", error);
        System.err.println("trimmed_samples=" + skipped + " peak packets=" + peak + ", output=" + (line == null ? "software" : "muted device"));
    }
}
