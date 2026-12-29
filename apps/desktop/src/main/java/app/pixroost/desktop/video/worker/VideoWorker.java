package app.pixroost.desktop.video.worker;

import java.io.*;
import java.lang.foreign.*;
import java.lang.invoke.MethodHandle;
import java.nio.file.*;
import java.util.concurrent.atomic.*;
import static app.pixroost.desktop.video.worker.VideoWire.*;
import static java.lang.foreign.ValueLayout.*;

/** One worker per uninterrupted interval. A new play or seek cannot inherit stale callbacks. */
public final class VideoWorker {
    private static final Arena ARENA = Arena.global();
    private static final Linker LINK = Linker.nativeLinker();
    private static final MemorySegment NIL = MemorySegment.NULL;
    private static MemorySegment frame;
    private static FramePipe frames;
    private static int width, height;
    private static long clockOffset;
    private static final DataInputStream IN = new DataInputStream(new FileInputStream(FileDescriptor.in));
    private static final DataOutputStream OUT = new DataOutputStream(new FileOutputStream(FileDescriptor.out));
    private static final AtomicBoolean FAILED = new AtomicBoolean();
    private static final AtomicInteger CLOSED = new AtomicInteger();
    private static SymbolLookup library;
    private static MethodHandle clock;
    private static long size;
    // Opening the same media twice must not share a cursor. Limit lifetime allocations in the worker.
    private static int opens;
    private static final long[] positions = new long[8];
    private static long startMs;
    private static volatile boolean positioned;
    private static volatile long firstFrame;
    private static volatile long frameElapsedMs;
    private static final byte[] block = new byte[MAX_READ];

    private static Object call(String name, FunctionDescriptor type, Object... args) throws Throwable {
        var address = library.find("libvlc_" + name).orElseThrow();
        return LINK.downcallHandle(address, type).invokeWithArguments(args);
    }

    private static MemorySegment callback(String method, FunctionDescriptor type) throws Exception {
        var target = java.lang.invoke.MethodHandles.lookup().findStatic(VideoWorker.class, method, type.toMethodType());
        return LINK.upcallStub(target, type, ARENA);
    }

    private static synchronized int open(MemorySegment opaque, MemorySegment context, MemorySegment length) {
        try {
            if (opens == positions.length) throw new IOException("Too many opens");
            context.reinterpret(ADDRESS.byteSize()).set(ADDRESS, 0, ARENA.allocateFrom(JAVA_INT, opens++));
            length.reinterpret(8).set(JAVA_LONG, 0, size);
            return 0;
        } catch (Throwable failure) { FAILED.set(true); return -1; }
    }

    private static synchronized long read(MemorySegment context, MemorySegment buffer, long length) {
        try {
            int amount = (int)Math.min(MAX_READ, length);
            if (amount <= 0) return -1;
            OUT.writeByte(READ);
            int cursor = context.reinterpret(4).get(JAVA_INT, 0);
            OUT.writeLong(positions[cursor]);
            OUT.writeInt(amount);
            OUT.flush();
            int received = IN.readInt();
            if (received < 0 || received > amount) throw new IOException();

            IN.readFully(block, 0, received);
            if (received > 0) MemorySegment.copy(block, 0, buffer.reinterpret(received), JAVA_BYTE, 0, received);
            positions[cursor] += received;
            return received;
        } catch (Throwable failure) { FAILED.set(true); return -1; }
    }

    private static synchronized int seek(MemorySegment context, long offset) {
        if (offset < 0 || offset > size) return -1;
        try {
            positions[context.reinterpret(4).get(JAVA_INT, 0)] = offset;
            return 0;
        } catch (Throwable failure) { FAILED.set(true); return -1; }
    }

    private static void close(MemorySegment context) { CLOSED.incrementAndGet(); }

    private static MemorySegment lock(MemorySegment context, MemorySegment planes) {
        try { planes.reinterpret(ADDRESS.byteSize()).set(ADDRESS, 0, frame); }
        catch (Throwable failure) { Runtime.getRuntime().halt(3); }
        return NIL;
    }

    private static void display(MemorySegment context, MemorySegment picture) {
        try {
            if (!positioned) return;
            long now = System.nanoTime();
            if (firstFrame == 0) firstFrame = now;
            frameElapsedMs = (now - firstFrame) / 1_000_000;
            frames.offer(frame);
        }
        catch (Throwable problem) { FAILED.set(true); }
    }

    private static synchronized void sound(MemorySegment context, MemorySegment samples, int count, long pts) {
        try {
            if (!positioned) return;
            if (count < 1 || count > MAX_SAMPLES) throw new IOException();
            var data = samples.reinterpret(count * 4L).toArray(JAVA_BYTE);
            OUT.writeByte(AUDIO);
            OUT.writeInt(count);
            OUT.writeLong(pts * 1000 + clockOffset);
            OUT.write(data);
            OUT.flush();
        } catch (Throwable failure) { FAILED.set(true); }
    }

    private static synchronized void progress(long millis) throws IOException {
        OUT.writeByte(TIME);
        OUT.writeLong(millis);
        OUT.flush();
    }

    // The JVM and libVLC have unrelated clock origins. Use the tightest round trip to estimate their offset.
    private static void calibrate() throws Throwable {
        long best = Long.MAX_VALUE;
        for (int i = 0; i < CLOCK_ROUNDS; ++i) {
            long start = (long)clock.invokeExact() * 1000;
            OUT.writeByte('C');
            OUT.flush();
            long parent = IN.readLong();
            long elapsed = (long)clock.invokeExact() * 1000 - start;
            if (elapsed >= 0 && elapsed < best) {
                best = elapsed;
                clockOffset = parent - (start + elapsed / 2);
            }
        }
        if (best > RTT_LIMIT_NS) throw new IOException("Clock calibration failed");
        OUT.writeByte('T');
        OUT.writeLong(best);
        OUT.flush();
    }

    private static void play(MemorySegment vlc) throws Throwable {
        var media = (MemorySegment)call("media_new_callbacks",
                FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS),
                vlc, callback("open", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS)),
                callback("read", FunctionDescriptor.of(JAVA_LONG, ADDRESS, ADDRESS, JAVA_LONG)),
                callback("seek", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_LONG)),
                callback("close", FunctionDescriptor.ofVoid(ADDRESS)), ARENA.allocate(8));
        if (media.equals(NIL)) throw new IllegalStateException("Media not created");
        try {
            call("media_add_option", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS), media, ARENA.allocateFrom(":demux=mp4"));
            var player = (MemorySegment)call("media_player_new_from_media", FunctionDescriptor.of(ADDRESS, ADDRESS), media);
            if (player.equals(NIL)) throw new IllegalStateException("Player not created");
            try {
                call("audio_set_callbacks", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS),
                        player, callback("sound", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT, JAVA_LONG)),
                        NIL, NIL, NIL, NIL, NIL);
                call("audio_set_format", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT, JAVA_INT),
                        player, ARENA.allocateFrom("S16N"), 48000, 2);
                call("video_set_callbacks", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS),
                        player, callback("lock", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS)),
                        NIL, callback("display", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS)), NIL);
                call("video_set_format", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT),
                        player, ARENA.allocateFrom("RV32"), width, height, frames.pitch());
                if ((int)call("media_player_play", FunctionDescriptor.of(JAVA_INT, ADDRESS), player) != 0)
                    throw new IllegalStateException("Play failed");
                var getState = LINK.downcallHandle(library.find("libvlc_media_player_get_state").orElseThrow(),
                        FunctionDescriptor.of(JAVA_INT, ADDRESS));
                var getTime = LINK.downcallHandle(library.find("libvlc_media_player_get_time").orElseThrow(),
                        FunctionDescriptor.of(JAVA_LONG, ADDRESS));
                while (!FAILED.get()) {
                    int state = (int)getState.invokeExact(player);
                    if (state == 6) break; // libvlc_Ended
                    if (state == 7 || state == 5) throw new IOException("Playback stopped");
                    if (!positioned && state == 4) { // libvlc_Paused
                        // Queue the seek before releasing the clock. A start-time option alone may
                        // publish frame zero several times before the demuxer reaches the requested GOP.
                        // VLC 3 can resolve an exact frame boundary to its predecessor. Step inside it.
                        call("media_player_set_time", FunctionDescriptor.ofVoid(ADDRESS, JAVA_LONG), player, startMs + 1);
                        positioned = true;
                        call("media_player_set_pause", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT), player, 0);
                    }
                    // On silent MP4 the reported clock can freeze even just above the seek target.
                    // Advance the fallback only on display callbacks, never on a heartbeat alone.
                    long mediaTime = (long)getTime.invokeExact(player);
                    progress(Math.max(mediaTime, startMs + frameElapsedMs));
                    Thread.sleep(80);
                }
            } finally {
                call("media_player_stop", FunctionDescriptor.ofVoid(ADDRESS), player);
                call("media_player_release", FunctionDescriptor.ofVoid(ADDRESS), player);
            }
        } finally {
            call("media_release", FunctionDescriptor.ofVoid(ADDRESS), media);
        }
    }

    public static void main(String[] args) {
        try { run(args); }
        catch (Throwable ignored) {
            // stderr carries binary video. Never disclose native error text or a local path.
            Runtime.getRuntime().halt(2);
        }
    }

    private static void run(String[] args) throws Throwable {
        if (args.length != 5) throw new IllegalArgumentException();
        size = Long.parseLong(args[1]);
        width = Integer.parseInt(args[2]);
        height = Integer.parseInt(args[3]);
        startMs = Long.parseLong(args[4]);
        positioned = startMs == 0;
        if (size <= 0 || startMs < 0 || width < 1 || height < 1 || Math.max(width, height) > 1920
                || Math.min(width, height) > 1080) throw new IllegalArgumentException();
        Path binary = Path.of(args[0]);
        DecoderBoundary.enforce(binary);
        frames = new FramePipe(width, height, FAILED);
        frame = ARENA.allocate((long)frames.pitch() * ((height + 31) & ~31), 64);
        library = SymbolLookup.libraryLookup(binary.toString(), ARENA);
        var version = (MemorySegment)call("get_version", FunctionDescriptor.of(ADDRESS));
        var name = version.reinterpret(128).getString(0).split(" ")[0];
        if (!name.startsWith("3.") || Runtime.Version.parse(name).compareTo(Runtime.Version.parse("3.0.24")) < 0)
            throw new IllegalStateException("Requires LibVLC 3.0.24+ within the 3.x ABI");
        clock = LINK.downcallHandle(library.find("libvlc_clock").orElseThrow(), FunctionDescriptor.of(JAVA_LONG));
        calibrate();
        String[] flags = {"--no-sub-autodetect-file", "--no-metadata-network-access", "--no-video-title-show",
                "--avcodec-hw=none", "--ignore-config", "--no-spu", "--no-plugins-cache", "--quiet"};
        if (!positioned) {
            flags = java.util.Arrays.copyOf(flags, flags.length + 1);
            flags[flags.length - 1] = "--start-paused";
        }
        var argv = ARENA.allocate(ADDRESS, flags.length);
        for (int i = 0; i < flags.length; ++i) argv.setAtIndex(ADDRESS, i, ARENA.allocateFrom(flags[i]));
        var vlc = (MemorySegment)call("new", FunctionDescriptor.of(ADDRESS, JAVA_INT, ADDRESS), flags.length, argv);
        if (vlc.equals(NIL)) throw new IllegalStateException("LibVLC setup failed");
        try { play(vlc); }
        finally { call("release", FunctionDescriptor.ofVoid(ADDRESS), vlc); }
        frames.finish();
        if (FAILED.get() || opens == 0 || CLOSED.get() != opens) throw new IllegalStateException("Callback failure");
        OUT.writeByte(END);
        OUT.flush();
    }
}
