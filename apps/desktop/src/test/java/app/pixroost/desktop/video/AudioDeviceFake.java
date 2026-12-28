package app.pixroost.desktop.video;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Gates write completion explicitly; close always releases a blocked write. */
final class AudioDeviceFake implements AudioDevice {
    final CountDownLatch writeEntered = new CountDownLatch(1);
    final CountDownLatch allowWrite = new CountDownLatch(1);
    final CountDownLatch writeExited = new CountDownLatch(1);
    final CountDownLatch released = new CountDownLatch(1);
    final AtomicInteger closes = new AtomicInteger();
    volatile boolean connected = true;
    volatile boolean failWrite;
    volatile long firstWrite;

    public int availableFrames() { return capacity(); }
    public long position() { return 0; }
    public int capacity() { return 48000 * 10; }
    public boolean open() { return connected; }
    public void start() {}

    public void write(byte[] pcm, int offset, int count) {
        firstWrite = System.nanoTime();
        writeEntered.countDown();
        try {
            if (!allowWrite.await(10, TimeUnit.SECONDS))
                throw new IllegalStateException("Test did not release audio write");
            if (failWrite) throw new IllegalStateException("Device disconnected during write");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        } finally {
            writeExited.countDown();
        }
    }

    public void close() {
        closes.incrementAndGet();
        connected = false;
        allowWrite.countDown();
        released.countDown();
    }
}
