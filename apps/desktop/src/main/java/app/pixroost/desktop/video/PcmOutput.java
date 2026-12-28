package app.pixroost.desktop.video;

import java.io.IOException;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.LockSupport;
import static app.pixroost.desktop.video.worker.VideoWire.*;

/** Each playback interval has its own line and queue. A slow or lost device cannot stall the frame reader. */
final class PcmOutput implements AutoCloseable {
    private record Packet(byte[] pcm, long due) {}
    private final ArrayBlockingQueue<Packet> pending = new ArrayBlockingQueue<>(80);
    private final CompletableFuture<Void> ready = new CompletableFuture<>();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicReference<AudioDevice> active = new AtomicReference<>();
    private final Thread worker;
    private volatile long lastProgress = System.nanoTime();
    private long observed, sent;
    private boolean started;
    private long startAt;
    private volatile boolean finishing;

    PcmOutput(AudioDevice.Factory factory, Runnable failed) {
        worker = Thread.ofPlatform().daemon().name("video-pcm").start(() -> {
            try {
                var endpoint = factory.create();
                active.set(endpoint);
                if (closed.get()) return;
                endpoint.prepare();
                ready.complete(null);
                if (!closed.get()) pump(endpoint);
            } catch (Exception failure) {
                ready.completeExceptionally(failure);
                if (!closed.get()) failed.run();
            } finally { release(); }
        });
    }

    void awaitReady() throws InterruptedException, IOException {
        try {
            ready.get(3, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException | CancellationException failure) {
            throw new IOException("Audio initialization unavailable", failure);
        }
    }

    void enqueue(byte[] samples, long deadline) throws IOException {
        if (closed.get() || !pending.offer(new Packet(samples, deadline))) throw new IOException("PCM queue unavailable");
        LockSupport.unpark(worker);
    }

    boolean stalled() {
        return !closed.get() && System.nanoTime() - lastProgress > TimeUnit.SECONDS.toNanos(3);
    }

    private void pump(AudioDevice line) throws IOException {
        long advanced = System.nanoTime();
        while (!closed.get()) {
            if (!line.open()) throw new IOException("Device lost");
            long now = System.nanoTime();
            lastProgress = now;
            if (!started && sent > 0 && now >= startAt) {
                line.start();
                started = true;
                advanced = now;
            }
            if (started) {
                long reported = line.position();
                if (reported < observed || reported < sent - line.capacity() || reported > sent)
                    reported = sent - (line.capacity() - line.availableFrames());
                if (reported > observed || sent == observed) advanced = now;
                observed = Math.max(observed, Math.min(sent, reported));
                if (now - advanced > TimeUnit.SECONDS.toNanos(2)) throw new IOException("Device stalled");
            }
            Packet next = pending.peek();
            // The primed line is already running. A future first packet must not play during the lead-in.
            long leadIn = sent == 0 ? 0 : 110_000_000L;
            if (next != null && now + leadIn >= next.due) {
                int count = next.pcm.length / SAMPLE_BYTES;
                long late = now - next.due + (sent - observed) * 1_000_000_000L / RATE;
                int trim = late > 60_000_000L ? (int)Math.min(count, late * RATE / 1_000_000_000L) : 0;
                if (line.availableFrames() >= count - trim) {
                    if (count > trim && !closed.get()) {
                        line.write(next.pcm, trim, count - trim);
                        if (sent == 0) startAt = next.due + trim * 1_000_000_000L / RATE;
                        sent += count - trim;
                    }
                    pending.poll();
                }
            } else if (finishing && next == null && sent == observed) return;
            LockSupport.parkNanos(2_000_000);
        }
    }

    void finish() throws InterruptedException, IOException {
        finishing = true;
        LockSupport.unpark(worker);
        worker.join(3000);
        if (worker.isAlive()) throw new IOException("Audio drain timed out");
    }

    private void release() {
        AudioDevice line = active.getAndSet(null);
        if (line != null) line.close();
    }

    public void close() {
        if (closed.compareAndSet(false, true)) {
            ready.cancel(false);
            pending.clear();
            LockSupport.unpark(worker);
            // A native write may hold the same driver lock as close. Never wait for it on the caller.
            if (active.get() != null) Thread.ofPlatform().daemon().name("video-pcm-close").start(this::release);
        }
    }
}
