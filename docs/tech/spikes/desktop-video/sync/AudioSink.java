import java.util.*;
import javax.sound.sampled.*;

// All markers are detected before muting. Only zero-filled stereo samples can reach the system device.
final class AudioSink implements AutoCloseable {
    private static final int RATE = 48000;
    private static final long MILLION = 1_000_000;
    private static final int LIMIT = 80;
    private final boolean hardware;
    private SourceDataLine line;
    private final Thread worker;
    private final Deque<Packet> pending = new ArrayDeque<>();
    private final Deque<Submission> submitted = new ArrayDeque<>();
    private final List<Hit> hits = new ArrayList<>();
    private long pausedAt;
    private long sent;
    private int peak, skipped, counterCorrections;
    private long observed;
    private long startAt;
    private boolean primed, started;
    private int epoch;
    private boolean closed;
    private boolean wasHigh;
    private Throwable error;

    // Presentation may precede the packet containing the rest of the ID. Keep one identity per onset.
    private static final class Pulse { int id = -1; }
    private record Packet(int count, long due, int onset, Pulse pulse) {}
    private record Submission(long frame, Pulse pulse) {}
    private Pulse current;
    private int inPulse;
    private long rightSum;
    synchronized List<Integer> ids() { return hits.stream().map(hit -> hit.pulse.id).toList(); }
    record Hit(int epoch, long time, Pulse pulse) {}

    AudioSink(boolean hardware) throws LineUnavailableException {
        this.hardware = hardware;
        if (hardware) startLine();
        worker = Thread.ofPlatform().daemon().name("silent-output").start(this::run);
    }

    private void startLine() throws LineUnavailableException {
        var format = new AudioFormat(RATE, 16, 2, true, false);
        line = AudioSystem.getSourceDataLine(format);
        // Queue 110 ms ahead of the audio deadline. Starting a nearly empty line caused
        // repeated underruns and discontinuities in the Windows device's frame counter.
        line.open(format, RATE / 5 * 4);
        primed = false;
        started = false;
        sent = 0;
        observed = 0;
    }

    synchronized void enqueue(byte[] audio, long due) {
        if (error != null) throw new IllegalStateException("Output stopped", error);
        if (closed || pending.size() >= LIMIT) throw new IllegalStateException("PCM queue overflow");
        int onset = -1;
        for (int i = 0; i < audio.length; i += 4) {
            int sample = (short)((audio[i] & 255) | audio[i + 1] << 8);
            boolean high = Math.abs(sample) > 1600;
            if (high && !wasHigh) {
                if (onset >= 0) throw new IllegalStateException("Split audio marker");
                onset = i / 4;
                current = new Pulse();
                inPulse = 0;
                rightSum = 0;
            }
            if (high) {
                // Decode the ID from the right-channel plateau, away from the AAC transient.
                if (inPulse >= 240 && inPulse < 720) rightSum += (short)((audio[i + 2] & 255) | audio[i + 3] << 8);
                if (++inPulse == 720) current.id = (int)Math.round(rightSum * 20.0 / (480 * 32768)) - 1;
            }
            wasHigh = high;
        }
        pending.addLast(new Packet(audio.length / 4, due, onset, current));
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
            pending.addLast(new Packet(p.count, p.due + shift, p.onset, p.pulse));
        }
        pausedAt = 0;
        if (line != null && started) line.start();
        if (primed && !started) startAt += shift;
        notifyAll();
    }

    synchronized void flush() {
        pending.clear();
        submitted.clear();
        current = null;
        wasHigh = false;
        epoch++;
        if (line != null) {
            line.stop();
            line.flush();
            // Device counters can jump backwards after flush. Start a fresh timeline on the next packet.
            line.close();
            line = null;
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

    private void pump() throws LineUnavailableException {
        if (hardware && line == null) {
            if (pending.isEmpty()) return;
            startLine();
        }
        long now = System.nanoTime();
        if (line != null && primed && !started && now >= startAt) {
            line.start();
            started = true;
        }
        long played = 0;
        if (line != null && started) {
            long reported = line.getLongFramePosition();
            long capacity = line.getBufferSize() / 4;
            if (reported < observed || reported < sent - capacity || reported > sent) {
                // Some Windows drivers reset the frame counter. Infer progress from the device buffer only
                // when the reported counter is inconsistent with the number of frames actually accepted.
                reported = sent - (line.getBufferSize() - line.available()) / 4;
                counterCorrections++;
            }
            observed = Math.max(observed, Math.min(sent, reported));
            played = observed;
        }
        while (started && !submitted.isEmpty() && submitted.getFirst().frame < played) {
            Submission mark = submitted.removeFirst();
            hits.add(new Hit(epoch, now - (played - mark.frame) * 1_000_000_000L / RATE, mark.pulse));
        }
        Packet next = pending.peekFirst();
        if (next == null) return;
        long lead = line == null ? 0 : 110 * MILLION;
        if (now + lead < next.due) return;
        if (line == null) {
            if (next.onset >= 0) {
                if (now < next.due + next.onset * 1_000_000_000L / RATE) return;
                hits.add(new Hit(epoch, now, next.pulse));
            }
        } else {
            // An underrun must not shift all subsequent audio. The line's frame counter stops in a gap.
            long queued = Math.max(0, sent - played);
            long late = now - next.due + queued * 1_000_000_000L / RATE;
            // Allow two PCM packets and a device polling interval before treating jitter as an underrun.
            int trim = late > 60 * MILLION ? (int)Math.min(next.count, late * RATE / 1_000_000_000L) : 0;
            int bytes = (next.count - trim) * 4;
            if (line.available() < bytes) return;
            if (next.onset >= 0) {
                if (trim > next.onset) throw new IllegalStateException("Late marker at " + hits.size() + " drift=" + late / MILLION
                        + "ms queued=" + queued + " played=" + played + " available=" + line.available());
                submitted.addLast(new Submission(sent + next.onset - trim, next.pulse));
            }
            if (bytes > 0 && line.write(new byte[bytes], 0, bytes) != bytes)
                throw new IllegalStateException("Partial PCM write");
            if (bytes > 0 && !primed) {
                startAt = next.due + trim * 1_000_000_000L / RATE;
                primed = true;
            }
            sent += next.count - trim;
            skipped += trim;
        }
        pending.removeFirst();
    }

    synchronized int skippedSamples() { return skipped; }

    synchronized List<Hit> hits() { return List.copyOf(hits); }

    public void close() throws InterruptedException {
        synchronized (this) {
            closed = true;
            flush();
            notifyAll();
        }
        worker.join(2000);
        if (worker.isAlive() || error != null) throw new IllegalStateException("Audio worker failed", error);
        System.err.println("trimmed_samples=" + skipped + " corrected_polls=" + counterCorrections +
                " peak packets=" + peak + ", output=" + (hardware ? "muted device" : "software"));
    }
}
