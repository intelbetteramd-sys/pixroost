package app.pixroost.desktop.video.worker;

import java.io.*;
import java.lang.foreign.MemorySegment;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;

/** Two transfer buffers and one native surface. Slow consumers only displace pending pictures. */
final class FramePipe {
    private final ArrayBlockingQueue<byte[]> free = new ArrayBlockingQueue<>(2);
    private final ArrayBlockingQueue<byte[]> pending = new ArrayBlockingQueue<>(1);
    private final Thread writer;
    private final int pitch;
    private final AtomicBoolean failed;
    private static final byte[] END = new byte[0];

    FramePipe(int width, int height, AtomicBoolean failed) {
        this.failed = failed;
        pitch = (width * 4 + 31) & ~31;
        free.add(new byte[pitch * height]);
        free.add(new byte[pitch * height]);
        writer = Thread.ofPlatform().daemon().name("video-pipe").start(this::write);
    }

    int pitch() { return pitch; }

    void offer(MemorySegment source) {
        byte[] next = pending.poll();
        if (next == null) next = free.poll();
        if (next == null) return;
        MemorySegment.copy(source, JAVA_BYTE, 0, next, 0, next.length);
        if (!pending.offer(next)) free.add(next);
    }

    private void write() {
        var out = new DataOutputStream(new FileOutputStream(FileDescriptor.err));
        try {
            for (;;) {
                byte[] next = pending.take();
                if (next == END) return;
                out.writeInt(VideoWire.FRAME);
                out.write(next);
                out.flush();
                free.add(next);
            }
        } catch (Throwable failure) { failed.set(true); }
    }

    void finish() throws InterruptedException, IOException {
        if (!pending.offer(END, 2, java.util.concurrent.TimeUnit.SECONDS)) throw new IOException();
        writer.join(2000);
        if (writer.isAlive()) throw new IOException();
    }
}
