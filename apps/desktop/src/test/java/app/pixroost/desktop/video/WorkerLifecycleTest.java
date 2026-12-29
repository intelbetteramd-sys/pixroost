package app.pixroost.desktop.video;

import app.pixroost.desktop.video.mp4.Mp4Profile;
import app.pixroost.sources.folder.data.FolderVideo;
import org.junit.Test;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;

/** Supplemental process fault tests; VideoFixtureTest covers the Room and FolderVideo route. */
public class WorkerLifecycleTest {
    @Test public void observeSyntheticPlaybackOnDisposableRunner() throws Exception {
        if (!enabled() || !"1".equals(System.getenv("PIXROOST_WORKER_AUDIT"))) return;
        // Audit the installed package in addition to the tests against disposable fixture paths.
        var app = InstalledVideo.IMAGE.resolve("app");
        Path mainJar;
        try (var jars = Files.list(app)) {
            mainJar = jars.filter(p -> p.getFileName().toString().matches("desktop-[0-9a-f]+[.]jar"))
                    .findFirst().orElseThrow();
        }
        var installation = new DecoderInstallation(InstalledVideo.IMAGE.resolve("runtime"),
                InstalledVideo.IMAGE.resolve("worker/pixroost-decoder.jar"), InstalledVideo.IMAGE.resolve("engine"),
                InstalledVideo.fingerprint(mainJar).orElseThrow(), true);
        installation.verifyFiles();
        try (var audit = new PlaybackAudit(installation);
             var clip = new Clip();
             var video = new DesktopVideo(clip, audit, Device::new)) {
            video.seek(10_000);
            video.play();
            await(() -> video.snapshot().state() == DesktopVideo.State.ENDED ||
                    video.snapshot().state() == DesktopVideo.State.FAILED);
            assertEquals(DesktopVideo.State.ENDED, video.snapshot().state());
            assertTrue(video.snapshot().frames() > 0);
        }
    }

    @Test public void ordinaryBuildHasNoApprovedInstallations() {
        var source = new FolderVideoFake();
        assertFalse(DesktopVideo.available());
        assertThrows(UnsupportedOperationException.class, () -> DesktopVideo.open(source));
        assertEquals(0, source.reads);
    }

    @Test public void missingAndMismatchedInstallationsCannotStartAWorker() throws Exception {
        if (!enabled()) return;
        try (var source = new Clip()) {
            var profile = Mp4Profile.inspect(source);
            var missing = new DecoderInstallation(root(), jar(), root().resolve("absent"), "invalid");
            var changed = new DecoderInstallation(runtime(), jar(), libraries(), "old-inventory");
            assertThrows(IOException.class, () -> missing.open(profile, source.getSize(), 0));
            assertThrows(IOException.class, () -> changed.open(profile, source.getSize(), 0));
        }
    }

    @Test public void stoppedFramePipeDoesNotStopAudioAndProcessDeathClearsBoth() throws Exception {
        if (!enabled()) return;
        var gate = new CountDownLatch(1);
        var reading = new CountDownLatch(1);
        var active = new AtomicReference<DecoderProcess>();
        var device = new Device();
        DecoderFactory actual = factory();
        DecoderFactory slow = (profile, size, offset) -> {
            var child = actual.open(profile, size, offset);
            active.set(child);
            return new DecoderProcess() {
                public boolean isAlive() { return child.isAlive(); }
                public InputStream output() { return child.output(); }
                public OutputStream input() { return child.input(); }
                public void close() { gate.countDown(); child.close(); }
                public InputStream frames() {
                    return new FilterInputStream(child.frames()) {
                        @Override public int read() throws IOException {
                            reading.countDown();
                            try {
                                if (!gate.await(25, TimeUnit.SECONDS)) throw new IOException("Timeout");
                            } catch (InterruptedException cancelled) { throw new InterruptedIOException(); }
                            return super.read();
                        }
                    };
                }
            };
        };
        try (var clip = new Clip(); var session = new DesktopVideo(clip, slow, () -> device)) {
            session.play();
            assertTrue(reading.await(20, TimeUnit.SECONDS));
            await(() -> device.count.get() > 48000);
            assertNull(session.frame());
            gate.countDown();
            await(() -> session.frame() != null);
            active.get().close();
            await(() -> session.snapshot().state() == DesktopVideo.State.FAILED && !device.open());
            assertNull(session.frame());
            assertFalse(active.get().isAlive());
        } finally { gate.countDown(); }
    }

    @Test public void disconnectStopsWorkerAndPausedRevocationClearsLastPicture() throws Exception {
        if (!enabled()) return;
        var actual = factory();
        for (boolean revoke : new boolean[]{true, false}) {
            var device = new Device();
            var active = new AtomicReference<DecoderProcess>();
            DecoderFactory tracked = (profile, size, offset) -> {
                var child = actual.open(profile, size, offset);
                active.set(child);
                return child;
            };
            try (var clip = new Clip(); var session = new DesktopVideo(clip, tracked, () -> device)) {
                session.play();
                await(() -> device.count.get() > 0 && session.snapshot().frames() > 0);
                if (revoke) {
                    session.pause();
                    assertNotNull(session.frame());
                    assertFalse(active.get().isAlive());
                    clip.close();
                } else device.close();
                await(() -> session.snapshot().state() == DesktopVideo.State.FAILED && !active.get().isAlive());
                assertNull(session.frame());
            }
        }
    }

    @Test public void closeInterruptsPendingReadAndDiscardsLatePackets() throws Exception {
        if (!enabled()) return;
        var actual = factory();
        var device = new Device();
        var reading = new CountDownLatch(1);
        var block = new AtomicBoolean();
        var active = new AtomicReference<DecoderProcess>();
        try (var source = new Clip() {
            @Override public int read(long offset, ByteBuffer out) {
                if (block.get()) {
                    reading.countDown();
                    try {
                        if (!closed.await(20, TimeUnit.SECONDS)) throw new AssertionError("Reader leaked");
                    } catch (InterruptedException e) { throw new IllegalStateException(e); }
                }
                return super.read(offset, out);
            }
        }; var session = new DesktopVideo(source, (profile, size, offset) -> {
            var child = actual.open(profile, size, offset);
            active.set(child);
            return child;
        }, () -> device)) {
            block.set(true);
            session.play();
            assertTrue(reading.await(20, TimeUnit.SECONDS));
            session.close();
            assertFalse(active.get().isAlive());
            assertEquals(0, device.count.get());
            assertNull(session.frame());
        }
    }

    @Test public void timeoutIsIndependentOfBlockedValidation() throws Exception {
        if (!enabled()) return;
        verifyStalledRead(false);
        verifyStalledRead(true);
    }

    private void verifyStalledRead(boolean pause) throws Exception {
        var reading = new CountDownLatch(1);
        var validating = new CountDownLatch(1);
        var armed = new AtomicBoolean();
        var clock = new AtomicLong();
        var actual = factory();
        var active = new AtomicReference<DecoderProcess>();
        try (var source = new Clip() {
            @Override public synchronized int read(long offset, ByteBuffer out) {
                if (armed.get()) {
                    reading.countDown();
                    waitUntilReleased(closed);
                }
                return super.read(offset, out);
            }
            @Override public void validate() {
                if (reading.getCount() == 0) validating.countDown();
                synchronized (this) { super.validate(); }
            }
        }; var session = new DesktopVideo(source, (profile, size, offset) -> {
            var child = actual.open(profile, size, offset);
            active.set(child);
            return child;
        }, Device::new, clock::get)) {
            armed.set(true);
            session.play();
            assertTrue(reading.await(20, TimeUnit.SECONDS));
            assertTrue(validating.await(5, TimeUnit.SECONDS));
            if (pause) {
                session.pause();
                assertEquals(DesktopVideo.State.PAUSED, session.snapshot().state());
            }
            clock.set(TimeUnit.SECONDS.toNanos(16));
            assertTrue(source.closed.await(4, TimeUnit.SECONDS));
            await(() -> !active.get().isAlive());
            assertEquals(DesktopVideo.State.FAILED, session.snapshot().state());
            assertNull(session.frame());
        }
    }

    @Test public void closeWaitsForTeardownAlreadyStartedByAReadError() throws Exception {
        if (!enabled()) return;
        var closing = new CountDownLatch(1);
        var released = new CompletableFuture<Void>();
        var fake = new DecoderProcess() {
            public InputStream output() { return InputStream.nullInputStream(); }
            public InputStream frames() { return InputStream.nullInputStream(); }
            public OutputStream input() { return OutputStream.nullOutputStream(); }
            public boolean isAlive() { return !released.isDone(); }
            public void close() {
                closing.countDown();
                released.join();
            }
        };
        try (var source = new Clip(); var session = new DesktopVideo(source, (p, bytes, offset) -> fake, Device::new)) {
            session.play();
            assertTrue(closing.await(4, TimeUnit.SECONDS));
            assertEquals(DesktopVideo.State.FAILED, session.snapshot().state());
            var started = new CountDownLatch(1);
            var done = CompletableFuture.runAsync(() -> {
                started.countDown();
                session.close();
            });
            try {
                assertTrue(started.await(4, TimeUnit.SECONDS));
                await(() -> session.snapshot().state() == DesktopVideo.State.CLOSED);
                assertThrows(TimeoutException.class, () -> done.get(100, TimeUnit.MILLISECONDS));
            } finally { released.complete(null); }
            done.get(4, TimeUnit.SECONDS);
            assertFalse(fake.isAlive());
        } finally { released.complete(null); }
    }

    @Test public void deviceMustBeReadyBeforeStartingTheDecoderClock() throws Exception {
        if (!enabled()) return;
        var ready = new CountDownLatch(1);
        var initializing = new CountDownLatch(1);
        var launch = new CountDownLatch(1);
        var early = new AtomicBoolean();
        try (var source = new Clip(); var session = new DesktopVideo(source, (profile, size, offset) -> {
            early.set(ready.getCount() != 0);
            launch.countDown();
            throw new IOException("Synthetic startup refusal");
        }, () -> {
            initializing.countDown();
            waitUntilReleased(ready);
            return new Device();
        })) {
            session.play();
            assertTrue(initializing.await(3, TimeUnit.SECONDS));
            assertEquals(1, launch.getCount());
            ready.countDown();
            assertTrue(launch.await(3, TimeUnit.SECONDS));
            assertFalse(early.get());
            await(() -> session.snapshot().state() == DesktopVideo.State.FAILED);
        } finally { ready.countDown(); }
    }

    @Test public void seekingWhilePlayingDropsOldFramesAndReachesEnd() throws Exception {
        if (!enabled()) return;
        var actual = factory();
        var last = new AtomicReference<DecoderProcess>();
        try (var source = new Clip(); var session = new DesktopVideo(source, (profile, size, offset) -> {
            var process = actual.open(profile, size, offset);
            last.set(process);
            return process;
        }, Device::new)) {
            session.play();
            await(() -> session.snapshot().frames() > 0);
            var first = last.get();
            session.seek(12_000);
            assertFalse(first.isAlive());
            await(() -> session.snapshot().positionMs() > 12_500);
            await(() -> session.snapshot().state() == DesktopVideo.State.ENDED);
            assertEquals(16_000, session.snapshot().positionMs());
            await(() -> !last.get().isAlive());
            session.play();
            await(() -> session.snapshot().state() == DesktopVideo.State.PLAYING);
            assertTrue(session.snapshot().positionMs() < 12_000);
        }
    }

    @Test public void interruptingReplayAllowsANewSilentOpeningFrame() throws Exception {
        if (!enabled()) return;
        var actual = factory();
        var replay = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var openings = new AtomicInteger();
        try (var source = new Clip(); var session = new DesktopVideo(source, (profile, size, offset) -> {
            if (offset == 0 && replay.getCount() != 0) {
                replay.countDown();
                waitUntilReleased(release);
                throw new IOException("Replay cancelled before the first frame");
            }
            return actual.open(profile, size, offset);
        }, () -> {
            openings.incrementAndGet();
            return new Device();
        })) {
            session.seek(14_000);
            session.play();
            await(() -> session.snapshot().state() == DesktopVideo.State.ENDED);
            assertNotNull(session.frame());
            session.play();
            assertTrue(replay.await(10, TimeUnit.SECONDS));
            session.pause();
            assertNull(session.frame());
            session.preview();
            await(() -> session.snapshot().state() == DesktopVideo.State.PAUSED);
            assertEquals(0, session.snapshot().positionMs());
            assertNotNull(session.frame());
            assertEquals(2, openings.get());
        } finally { release.countDown(); }
    }

    @Test public void inconclusiveCheckOnPauseRevokesAnAlreadyDisplayedFrame() throws Exception {
        if (!enabled()) return;
        var hold = new AtomicBoolean();
        var entered = new CountDownLatch(1);
        var clock = new AtomicLong();
        try (var source = new Clip() {
            @Override public void validate() {
                if (hold.get()) {
                    entered.countDown();
                    waitUntilReleased(closed);
                }
                super.validate();
            }
        }; var session = new DesktopVideo(source, factory(), Device::new, clock::get)) {
            session.play();
            await(() -> session.snapshot().frames() > 0);
            session.pause();
            assertNotNull(session.frame());
            hold.set(true);
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            clock.set(TimeUnit.SECONDS.toNanos(16));
            assertTrue(source.closed.await(4, TimeUnit.SECONDS));
            assertEquals(DesktopVideo.State.FAILED, session.snapshot().state());
            assertNull(session.frame());
        }
    }

    @Test public void stuckNativeAudioWriteAndCloseCannotKeepTheProcessAlive() throws Exception {
        if (!enabled()) return;
        var actual = factory();
        var entered = new CountDownLatch(1);
        var unblock = new CountDownLatch(1);
        var active = new AtomicReference<DecoderProcess>();
        var device = new Device() {
            @Override public synchronized void write(byte[] pcm, int offset, int frames) {
                entered.countDown();
                waitUntilReleased(unblock);
            }
            @Override public synchronized void close() { super.close(); }
        };
        try (var source = new Clip(); var session = new DesktopVideo(source, (p, bytes, offset) -> {
            var child = actual.open(p, bytes, offset);
            active.set(child);
            return child;
        }, () -> device)) {
            session.play();
            assertTrue(entered.await(20, TimeUnit.SECONDS));
            var paused = CompletableFuture.runAsync(session::pause);
            paused.get(5, TimeUnit.SECONDS);
            assertFalse(active.get().isAlive());
        } finally { unblock.countDown(); }
        await(() -> !device.open());
    }

    private static void waitUntilReleased(CountDownLatch latch) {
        try {
            if (!latch.await(30, TimeUnit.SECONDS)) throw new AssertionError("Worker did not stop");
        } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
    }

    private static void await(BooleanSupplier done) throws Exception {
        long start = System.nanoTime();
        while (!done.getAsBoolean()) {
            if (System.nanoTime() - start > TimeUnit.SECONDS.toNanos(20)) fail("Playback deadline");
            Thread.sleep(10);
        }
    }

    private static boolean enabled() { return System.getProperty("pixroost.videoFixture") != null; }
    private static Path root() { return Path.of(System.getProperty("pixroost.videoFixture")).toAbsolutePath(); }
    private static Path jar() { return root().resolve("worker/pixroost-decoder.jar"); }
    private static Path libraries() { return root().resolve("engine"); }
    private static Path runtime() { return root().resolve("jre"); }
    private static DecoderFactory factory() throws IOException {
        return new DecoderInstallation(runtime(), jar(), libraries(), RuntimeInventory.digest(libraries(), jar(), runtime()));
    }

    private static class Clip implements FolderVideo {
        final CountDownLatch closed = new CountDownLatch(1);
        final FileChannel input;
        final long size;
        Clip() throws IOException {
            input = FileChannel.open(root().resolve("clip.mp4"), StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
            size = input.size();
        }
        public long getSize() { return size; }
        public void validate() { if (!input.isOpen()) throw new IllegalStateException("Revoked"); }
        public int read(long offset, ByteBuffer data) {
            try { return input.read(data, offset); }
            catch (IOException e) { throw new UncheckedIOException(e); }
        }
        public void close() {
            closed.countDown();
            try { input.close(); } catch (IOException e) { throw new UncheckedIOException(e); }
        }
    }

    private static class Device implements AudioDevice {
        private final AtomicInteger count = new AtomicInteger();
        private volatile boolean open = true;
        public boolean open() { return open; }
        public int availableFrames() { return 9600; }
        public int capacity() { return 9600; }
        public long position() { return count.get(); }
        public void start() {}
        public void close() { open = false; }
        public void write(byte[] pcm, int offset, int frames) { count.addAndGet(frames); }
    }
}
