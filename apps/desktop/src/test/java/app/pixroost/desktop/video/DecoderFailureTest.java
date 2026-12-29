package app.pixroost.desktop.video;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sound.sampled.LineUnavailableException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static app.pixroost.desktop.video.worker.VideoWire.*;
import static org.junit.Assert.*;

/** Pure host-side regressions. Real worker lifecycle and revocation are tested separately. */
public class DecoderFailureTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void repeatedPositionDoesNotKeepPlaybackAlive() {
        var progress = new PlaybackProgress(0);
        progress.record(42, 0);
        for (int second = 1; second <= 16; second++) {
            progress.record(42, TimeUnit.SECONDS.toNanos(second));
        }
        assertTrue(progress.stalled(TimeUnit.SECONDS.toNanos(16)));
    }

    @Test
    public void onlyAdvancingPositionResetsStallDeadline() {
        var progress = new PlaybackProgress(0);
        progress.record(100, 0);
        progress.record(99, TimeUnit.SECONDS.toNanos(14));
        assertFalse(progress.stalled(TimeUnit.SECONDS.toNanos(15)));
        assertTrue(progress.stalled(TimeUnit.SECONDS.toNanos(15) + 1));
        progress.record(101, TimeUnit.SECONDS.toNanos(16));
        assertFalse(progress.stalled(TimeUnit.SECONDS.toNanos(31)));
        assertTrue(progress.stalled(TimeUnit.SECONDS.toNanos(31) + 1));
    }

    @Test
    public void missingProgressEventuallyStalls() {
        var progress = new PlaybackProgress(100);
        assertFalse(progress.stalled(100 + TimeUnit.SECONDS.toNanos(15)));
        assertTrue(progress.stalled(101 + TimeUnit.SECONDS.toNanos(15)));
    }

    @Test
    public void rejectsInvalidReadRangesBeforeTouchingSource() throws Exception {
        for (long offset : new long[] {-1, 5, Long.MAX_VALUE}) {
            rejectRead(offset, 1);
        }
        for (int count : new int[] {Integer.MIN_VALUE, -1, 0, MAX_READ + 1, Integer.MAX_VALUE}) {
            rejectRead(0, count);
        }
    }

    @Test
    public void rejectsUnknownMessagesAndTruncatedHeaders() throws Exception {
        rejectMessage(new byte[] {0});
        rejectMessage(new byte[] {(byte) READ});
        rejectMessage(new byte[] {(byte) AUDIO, 0});
        rejectMessage(new byte[] {(byte) TIME, 0});
        rejectMessage(new byte[0]);
    }

    @Test
    public void rejectsMissingOrIncompleteCalibration() throws Exception {
        for (byte[] bytes : new byte[][] {new byte[0], {(byte) READY}, {(byte) CLOCK}}) {
            var source = new FolderVideoFake();
            var process = new DecoderProcessFake(bytes);
            assertThrows(IOException.class, () -> receive(source, process));
            assertEquals(0, source.reads);
        }
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        for (int i = 0; i < CLOCK_ROUNDS; i++) out.writeByte(CLOCK);
        out.writeByte(END);
        assertThrows(IOException.class, () -> receive(new FolderVideoFake(),
                new DecoderProcessFake(bytes.toByteArray())));
    }

    @Test
    public void rejectsInvalidClockUncertainty() throws Exception {
        for (long rtt : new long[] {-1, RTT_LIMIT_NS + 1, Long.MAX_VALUE}) {
            var process = new DecoderProcessFake(transcript(rtt, out -> out.writeByte(END)));
            assertThrows(IOException.class, () -> receive(new FolderVideoFake(), process));
            assertEquals(CLOCK_ROUNDS * Long.BYTES, process.replies.size());
        }
    }

    @Test
    public void rejectsOversizedOrOverflowingPcmCountsBeforeDelivery() throws Exception {
        for (int count : new int[] {Integer.MIN_VALUE, -1, 0, MAX_SAMPLES + 1, Integer.MAX_VALUE}) {
            var process = new DecoderProcessFake(transcript(0, out -> {
                out.writeByte(AUDIO);
                out.writeInt(count);
                out.writeLong(System.nanoTime());
            }));
            IOException failure = assertThrows(IOException.class,
                    () -> receive(new FolderVideoFake(), process));
            assertEquals("Invalid PCM packet", failure.getMessage());
        }
    }

    @Test
    public void rejectsPcmOutsideDeadlineWindow() throws Exception {
        for (long delta : new long[] {-TimeUnit.HOURS.toNanos(1), TimeUnit.HOURS.toNanos(1)}) {
            var process = new DecoderProcessFake(transcript(0, out -> {
                out.writeByte(AUDIO);
                out.writeInt(1);
                out.writeLong(System.nanoTime() + delta);
            }));
            IOException failure = assertThrows(IOException.class,
                    () -> receive(new FolderVideoFake(), process));
            assertEquals("Invalid PCM packet", failure.getMessage());
        }
    }

    @Test
    public void truncatedPcmNeverReachesSink() throws Exception {
        var process = new DecoderProcessFake(transcript(0, out -> {
            out.writeByte(AUDIO);
            out.writeInt(MAX_SAMPLES);
            out.writeLong(System.nanoTime());
            out.write(new byte[MAX_SAMPLES * SAMPLE_BYTES - 1]);
        }));
        assertThrows(EOFException.class, () -> receive(new FolderVideoFake(), process));
    }

    @Test
    public void maximumPcmPacketIsDeliveredIntact() throws Exception {
        byte[] expected = new byte[MAX_SAMPLES * SAMPLE_BYTES];
        Arrays.fill(expected, (byte) 0x5a);
        long deadline = System.nanoTime();
        var delivered = new AtomicInteger();
        var process = new DecoderProcessFake(transcript(0, out -> {
            out.writeByte(AUDIO);
            out.writeInt(MAX_SAMPLES);
            out.writeLong(deadline);
            out.write(expected);
            out.writeByte(END);
        }));
        new DecoderChannel(new FolderVideoFake(), process).receive(
                position -> fail("Unexpected progress"), (pcm, due) -> {
                    assertArrayEquals(expected, pcm);
                    assertEquals(deadline, due);
                    delivered.incrementAndGet();
                });
        assertEquals(1, delivered.get());
    }

    @Test
    public void rejectsNonprogressingOrInconsistentSourceReads() throws Exception {
        for (int result : new int[] {-1, 0, 1, MAX_READ + 1}) {
            var source = new FolderVideoFake();
            source.result = result;
            var process = readRequest(0, MAX_READ);
            IOException failure = assertThrows(IOException.class, () -> receive(source, process));
            assertEquals("Incomplete video read", failure.getMessage());
            assertEquals(1, source.reads);
            assertEquals(CLOCK_ROUNDS * Long.BYTES, process.replies.size());
        }
    }

    @Test
    public void shortReadAndEofAreValidResponses() throws Exception {
        var source = new FolderVideoFake();
        source.readLimit = 2;
        var process = new DecoderProcessFake(transcript(RTT_LIMIT_NS, out -> {
            writeRead(out, 0, MAX_READ);
            writeRead(out, source.getSize(), 1);
            out.writeByte(END);
        }));
        receive(source, process);
        var replies = new DataInputStream(new ByteArrayInputStream(process.replies.toByteArray()));
        for (int i = 0; i < CLOCK_ROUNDS; i++) replies.readLong();
        assertEquals(2, replies.readInt());
        assertArrayEquals(new byte[] {11, 22}, replies.readNBytes(2));
        assertEquals(0, replies.readInt());
        assertEquals(-1, replies.read());
        assertEquals(2, source.reads);
    }

    @Test
    public void repeatedWorkerTimeMessagesStillTripProgressWatchdog() throws Exception {
        var progress = new PlaybackProgress(0);
        var now = new java.util.concurrent.atomic.AtomicLong();
        var process = new DecoderProcessFake(transcript(0, out -> {
            for (int i = 0; i <= 16; i++) {
                out.writeByte(TIME);
                out.writeLong(7);
            }
            out.writeByte(END);
        }));
        new DecoderChannel(new FolderVideoFake(), process).receive(
                value -> progress.record(value, TimeUnit.SECONDS.toNanos(now.getAndIncrement())),
                (pcm, deadline) -> fail("Unexpected audio"));
        assertEquals(17, now.get());
        assertTrue(progress.stalled(TimeUnit.SECONDS.toNanos(16)));
    }

    @Test
    public void sinkFailureStopsChannelBeforeFollowingSourceRequest() throws Exception {
        var source = new FolderVideoFake();
        var expected = new IOException("Output unavailable");
        var process = new DecoderProcessFake(transcript(0, out -> {
            out.writeByte(AUDIO);
            out.writeInt(1);
            out.writeLong(System.nanoTime());
            out.write(new byte[SAMPLE_BYTES]);
            writeRead(out, 0, 1);
            out.writeByte(END);
        }));
        assertSame(expected, assertThrows(IOException.class,
                () -> new DecoderChannel(source, process).receive(
                        position -> fail("Unexpected progress"), (pcm, deadline) -> { throw expected; })));
        assertEquals(0, source.reads);
    }

    @Test
    public void unavailableAudioDeviceReportsFailureOnce() throws Exception {
        var failed = new CountDownLatch(1);
        var failures = new AtomicInteger();
        try (var output = new PcmOutput(() -> {
            throw new LineUnavailableException("No device");
        }, () -> { failures.incrementAndGet(); failed.countDown(); })) {
            await(failed, "Device initialization failure");
            output.finish();
            assertEquals(1, failures.get());
        }
    }

    @Test
    public void firstPacketWaitsForItsOwnDeadlineEvenOnAPrimedLine() throws Exception {
        var device = new AudioDeviceFake();
        try (var output = new PcmOutput(() -> device, () -> fail("Unexpected audio failure"))) {
            output.awaitReady();
            long due = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(200);
            enqueueForWrite(output, due);
            await(device.writeEntered, "First PCM packet");
            assertTrue(device.firstWrite >= due);
        }
    }

    @Test
    public void lostAudioDeviceReportsFailureAndClosesOnce() throws Exception {
        var device = new AudioDeviceFake();
        device.connected = false;
        var failures = new AtomicInteger();
        try (var output = new PcmOutput(() -> device, failures::incrementAndGet)) {
            await(device.released, "Lost device release");
            output.finish();
            assertEquals(1, failures.get());
        }
        assertEquals(1, device.closes.get());
    }

    @Test
    public void deviceLostDuringWriteReportsFailureAndReleasesLine() throws Exception {
        var device = new AudioDeviceFake();
        var failures = new AtomicInteger();
        try (var output = new PcmOutput(() -> device, failures::incrementAndGet)) {
            enqueueForWrite(output);
            await(device.writeEntered, "PCM write entry");
            device.failWrite = true;
            device.allowWrite.countDown();
            await(device.released, "Failed write release");
            output.finish();
            assertEquals(1, failures.get());
        }
        assertEquals(1, device.closes.get());
    }

    @Test
    public void stationaryAudioPositionReportsFailureEvenWhenDeviceRemainsOpen() throws Exception {
        var device = new AudioDeviceFake();
        device.allowWrite.countDown();
        var failures = new AtomicInteger();
        try (var output = new PcmOutput(() -> device, failures::incrementAndGet)) {
            enqueueForWrite(output);
            await(device.writeExited, "PCM accepted by device");
            // The fake keeps reporting position zero. Wait for the production watchdog's signal.
            await(device.released, "Stationary playback position failure");
            output.finish();
            assertEquals(1, failures.get());
        }
        assertEquals(1, device.closes.get());
    }

    @Test
    public void hungWriteTimesOutDrainAndCloseUnblocksIt() throws Exception {
        var device = new AudioDeviceFake();
        var failures = new AtomicInteger();
        var output = new PcmOutput(() -> device, failures::incrementAndGet);
        try {
            enqueueForWrite(output);
            await(device.writeEntered, "Blocked PCM write entry");
            IOException failure = assertThrows(IOException.class, output::finish);
            assertEquals("Audio drain timed out", failure.getMessage());
            assertTrue("Blocked write must be visible to watchdog", output.stalled());
        } finally {
            output.close();
        }
        await(device.writeExited, "Close must release blocked write");
        output.finish();
        assertFalse(output.stalled());
        assertEquals(0, failures.get());
        assertEquals(1, device.closes.get());
        assertThrows(IOException.class, () -> output.enqueue(new byte[SAMPLE_BYTES], 0));
    }

    @Test
    public void fullPcmQueueRejectsOverflowWithoutBlocking() throws Exception {
        var device = new AudioDeviceFake();
        var creating = new CountDownLatch(1);
        var allowCreate = new CountDownLatch(1);
        var failures = new AtomicInteger();
        var output = new PcmOutput(() -> {
            creating.countDown();
            awaitFactory(allowCreate);
            return device;
        }, failures::incrementAndGet);
        try {
            await(creating, "Factory entry");
            for (int i = 0; i < 80; i++) output.enqueue(new byte[SAMPLE_BYTES], 0);
            assertThrows(IOException.class, () -> output.enqueue(new byte[SAMPLE_BYTES], 0));
        } finally {
            output.close();
            allowCreate.countDown();
        }
        output.finish();
        assertEquals(0, failures.get());
        assertEquals(1, device.closes.get());
    }

    @Test
    public void closeDuringDeviceCreationReleasesLateDeviceWithoutFailure() throws Exception {
        var device = new AudioDeviceFake();
        var creating = new CountDownLatch(1);
        var allowCreate = new CountDownLatch(1);
        var failures = new AtomicInteger();
        var output = new PcmOutput(() -> {
            creating.countDown();
            awaitFactory(allowCreate);
            return device;
        }, failures::incrementAndGet);
        try {
            await(creating, "Factory entry");
        } finally {
            output.close();
            output.close();
            allowCreate.countDown();
        }
        output.finish();
        assertEquals(1, device.closes.get());
        assertEquals(0, failures.get());
        assertEquals(1, device.writeEntered.getCount());
    }

    @Test
    public void inventoryIsStableAndRequiresAnExpectedDigest() throws Exception {
        var paths = installation();
        String expected = RuntimeInventory.digest(paths[0], paths[1], paths[2]);
        assertEquals(expected, RuntimeInventory.digest(paths[0], paths[1], paths[2]));
        assertTrue(RuntimeInventory.matches(paths[0], paths[1], paths[2], expected));
        for (String invalid : new String[] {null, "", " ", "incorrect"}) {
            assertFalse(RuntimeInventory.matches(paths[0], paths[1], paths[2], invalid));
        }
    }

    @Test
    public void rejectsPluginReplacementWithSameSizeAndTimestamp() throws Exception {
        var paths = installation();
        String expected = RuntimeInventory.digest(paths[0], paths[1], paths[2]);
        replacePreservingMetadata(paths[0].resolve("plugins/codec.bin"));
        assertFalse(RuntimeInventory.matches(paths[0], paths[1], paths[2], expected));
    }

    @Test
    public void rejectsWorkerReplacementWithSameSizeAndTimestamp() throws Exception {
        var paths = installation();
        String expected = RuntimeInventory.digest(paths[0], paths[1], paths[2]);
        replacePreservingMetadata(paths[1]);
        assertFalse(RuntimeInventory.matches(paths[0], paths[1], paths[2], expected));
    }

    @Test
    public void rejectsRuntimeLibraryReplacement() throws Exception {
        var paths = installation();
        String expected = RuntimeInventory.digest(paths[0], paths[1], paths[2]);
        replacePreservingMetadata(paths[2].resolve("lib/modules"));
        assertFalse(RuntimeInventory.matches(paths[0], paths[1], paths[2], expected));
    }

    @Test
    public void rejectsRuntimeLauncherReplacement() throws Exception {
        var paths = installation();
        String expected = RuntimeInventory.digest(paths[0], paths[1], paths[2]);
        replacePreservingMetadata(paths[2].resolve("bin/java.exe"));
        replacePreservingMetadata(paths[2].resolve("bin/java"));
        assertFalse(RuntimeInventory.matches(paths[0], paths[1], paths[2], expected));
    }

    @Test
    public void inventoryIncludesPluginNamesAndAddedOrRemovedEntries() throws Exception {
        var paths = installation();
        String expected = RuntimeInventory.digest(paths[0], paths[1], paths[2]);
        Path plugin = paths[0].resolve("plugins/codec.bin");
        Path renamed = plugin.resolveSibling("other.bin");
        Files.move(plugin, renamed);
        assertFalse(RuntimeInventory.matches(paths[0], paths[1], paths[2], expected));
        Files.move(renamed, plugin);
        assertTrue(RuntimeInventory.matches(paths[0], paths[1], paths[2], expected));
        Path extra = paths[0].resolve("plugins/extra.bin");
        Files.write(extra, new byte[] {9});
        assertFalse(RuntimeInventory.matches(paths[0], paths[1], paths[2], expected));
        Files.delete(extra);
        assertTrue(RuntimeInventory.matches(paths[0], paths[1], paths[2], expected));
        Files.delete(plugin);
        assertFalse(RuntimeInventory.matches(paths[0], paths[1], paths[2], expected));
    }

    private static void rejectRead(long offset, int count) throws Exception {
        var source = new FolderVideoFake();
        var process = readRequest(offset, count);
        IOException failure = assertThrows(IOException.class, () -> receive(source, process));
        assertEquals("Invalid video range", failure.getMessage());
        assertEquals(0, source.reads);
        assertEquals(CLOCK_ROUNDS * Long.BYTES, process.replies.size());
    }

    private static void rejectMessage(byte[] message) throws Exception {
        var process = new DecoderProcessFake(transcript(0, out -> out.write(message)));
        assertThrows(IOException.class, () -> receive(new FolderVideoFake(), process));
    }

    private static DecoderProcessFake readRequest(long offset, int count) throws IOException {
        return new DecoderProcessFake(transcript(0, out -> {
            writeRead(out, offset, count);
            out.writeByte(END);
        }));
    }

    private static void writeRead(DataOutputStream out, long offset, int count) throws IOException {
        out.writeByte(READ);
        out.writeLong(offset);
        out.writeInt(count);
    }

    private static void receive(FolderVideoFake source, DecoderProcessFake process) throws IOException {
        new DecoderChannel(source, process).receive(position -> fail("Unexpected progress"),
                (pcm, deadline) -> fail("Invalid PCM reached sink"));
    }

    private static byte[] transcript(long rtt, Message message) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        for (int i = 0; i < CLOCK_ROUNDS; i++) out.writeByte(CLOCK);
        out.writeByte(READY);
        out.writeLong(rtt);
        message.write(out);
        return bytes.toByteArray();
    }

    private static void enqueueForWrite(PcmOutput output) throws IOException {
        enqueueForWrite(output, System.nanoTime());
    }

    private static void enqueueForWrite(PcmOutput output, long due) throws IOException {
        // PcmOutput accepts batches independently of wire packet limits. Keep a writable tail
        // for longer than the bounded write-entry wait, so scheduling cannot trim it all away.
        output.enqueue(new byte[RATE * SAMPLE_BYTES * 10], due);
    }

    private static void await(CountDownLatch signal, String description) throws InterruptedException {
        assertTrue(description, signal.await(5, TimeUnit.SECONDS));
    }

    private static void awaitFactory(CountDownLatch signal) throws LineUnavailableException {
        try {
            if (!signal.await(10, TimeUnit.SECONDS)) throw new LineUnavailableException("Factory gate timed out");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new LineUnavailableException("Factory interrupted");
        }
    }

    private Path[] installation() throws IOException {
        Path directory = temporary.newFolder().toPath();
        Path libraries = Files.createDirectory(directory.resolve("libraries"));
        Files.createDirectory(libraries.resolve("plugins"));
        Files.write(libraries.resolve("plugins/codec.bin"), new byte[] {1, 2, 3});
        Files.write(libraries.resolve("libvlc.bin"), new byte[] {4, 5});
        Path worker = Files.write(directory.resolve("worker.jar"), new byte[] {6, 7, 8});
        Path runtime = Files.createDirectory(directory.resolve("runtime"));
        Files.createDirectory(runtime.resolve("bin"));
        Files.createDirectory(runtime.resolve("lib"));
        Files.write(runtime.resolve("bin/java.exe"), new byte[] {9, 10});
        Files.write(runtime.resolve("bin/java"), new byte[] {9, 10});
        Files.write(runtime.resolve("lib/modules"), new byte[] {11, 12});
        return new Path[] {libraries, worker, runtime};
    }

    private static void replacePreservingMetadata(Path file) throws IOException {
        FileTime modified = Files.getLastModifiedTime(file);
        byte[] before = Files.readAllBytes(file);
        byte[] after = Arrays.copyOf(before, before.length);
        after[0] ^= 0x7f;
        Files.write(file, after);
        Files.setLastModifiedTime(file, modified);
        assertEquals(before.length, Files.size(file));
        assertEquals(modified, Files.getLastModifiedTime(file));
    }

    @FunctionalInterface
    private interface Message {
        void write(DataOutputStream out) throws IOException;
    }
}
