import java.io.*;
import java.lang.foreign.*;
import java.lang.invoke.MethodHandle;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;
import static java.lang.foreign.ValueLayout.*;

// Single-use child for the generated fixture only. stdout is a framed, binary pipe to the parent.
public final class DecoderProbe {
    private static final Arena ARENA = Arena.global();
    private static final Linker LINK = Linker.nativeLinker();
    private static final MemorySegment NIL = MemorySegment.NULL;
    private static MemorySegment frame;
    private static byte[] pixels;
    private static int width, height;
    private static long clockOffset;
    private static final DataInputStream IN = new DataInputStream(new FileInputStream(FileDescriptor.in));
    private static final DataOutputStream OUT = new DataOutputStream(new FileOutputStream(FileDescriptor.out));
    private static final AtomicBoolean FAILED = new AtomicBoolean();
    private static final AtomicBoolean REFUSED = new AtomicBoolean();
    private static final AtomicInteger CLOSED = new AtomicInteger();
    private static SymbolLookup library;
    private static MethodHandle clock;
    private static long size;
    private static long position;
    private static boolean revoked;

    private static Object call(String name, FunctionDescriptor type, Object... args) throws Throwable {
        var address = library.find("libvlc_" + name).orElseThrow();
        return LINK.downcallHandle(address, type).invokeWithArguments(args);
    }

    private static MemorySegment callback(String method, FunctionDescriptor type) throws Exception {
        var target = java.lang.invoke.MethodHandles.lookup().findStatic(DecoderProbe.class, method, type.toMethodType());
        return LINK.upcallStub(target, type, ARENA);
    }

    private static int open(MemorySegment opaque, MemorySegment context, MemorySegment length) {
        try {
            context.reinterpret(ADDRESS.byteSize()).set(ADDRESS, 0, opaque);
            length.reinterpret(8).set(JAVA_LONG, 0, size);
            return 0;
        } catch (Throwable failure) { FAILED.set(true); return -1; }
    }

    private static synchronized long read(MemorySegment context, MemorySegment buffer, long length) {
        try {
            int amount = (int)Math.min(65536, length);
            if (amount <= 0) return -1;
            OUT.writeByte('R');
            OUT.writeLong(position);
            OUT.writeInt(amount);
            OUT.flush();
            int received = IN.readInt();
            if (received == -1 && revoked) { REFUSED.set(true); return -1; }
            if (revoked || received < 0 || received > amount) throw new IOException();
            byte[] data = new byte[received];
            IN.readFully(data);
            if (received > 0) buffer.reinterpret(received).copyFrom(MemorySegment.ofArray(data));
            position += received;
            return received;
        } catch (Throwable failure) { FAILED.set(true); return -1; }
    }

    private static synchronized int seek(MemorySegment context, long offset) {
        if (offset < 0 || offset > size) return -1;
        position = offset;
        return 0;
    }

    private static void close(MemorySegment context) { CLOSED.incrementAndGet(); }

    private static MemorySegment lock(MemorySegment context, MemorySegment planes) {
        try { planes.reinterpret(ADDRESS.byteSize()).set(ADDRESS, 0, frame); }
        catch (Throwable failure) { Runtime.getRuntime().halt(3); }
        return NIL;
    }

    private static synchronized void display(MemorySegment context, MemorySegment picture) {
        if (revoked) return;
        try {
            OUT.writeByte('V');
            MemorySegment.copy(frame, JAVA_BYTE, 0, pixels, 0, pixels.length);
            OUT.write(pixels);
            OUT.flush();
        } catch (Throwable failure) { FAILED.set(true); }
    }

    private static synchronized void sound(MemorySegment context, MemorySegment samples, int count, long pts) {
        if (revoked) return;
        try {
            if (count < 1 || count > 8192) throw new IOException();
            var data = samples.reinterpret(count * 4L).toArray(JAVA_BYTE);
            OUT.writeByte('A');
            OUT.writeInt(count);
            OUT.writeLong(pts * 1000 + clockOffset);
            OUT.write(data);
            OUT.flush();
        } catch (Throwable failure) { FAILED.set(true); }
    }

    private static synchronized void signal(int event) {
        if (revoked) return;
        if (event == 'X') revoked = true;
        try {
            OUT.writeByte(event);
            OUT.flush();
        } catch (Throwable failure) { FAILED.set(true); }
    }

    private static void flush(MemorySegment context, long pts) { signal('F'); }
    private static void pause(MemorySegment context, long pts) { signal('P'); }
    private static void resume(MemorySegment context, long pts) { signal('U'); }

    private static void await(BooleanSupplier condition) throws Exception {
        long start = System.nanoTime();
        while (!condition.getAsBoolean()) {
            if (FAILED.get() || System.nanoTime() - start > TimeUnit.SECONDS.toNanos(12))
                throw new IllegalStateException("Media timed out");
            Thread.sleep(10);
        }
    }

    private static long positionMs(MemorySegment player) {
        try {
            return (long)call("media_player_get_time", FunctionDescriptor.of(JAVA_LONG, ADDRESS), player);
        } catch (Throwable e) { throw new IllegalStateException(e); }
    }

    // The JVM and libVLC have unrelated clock origins. Use the tightest round trip to estimate their offset.
    private static void calibrate() throws Throwable {
        long best = Long.MAX_VALUE;
        for (int i = 0; i < 16; ++i) {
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
        if (best > 10_000_000L) throw new IOException("Clock calibration failed");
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
                var event = FunctionDescriptor.ofVoid(ADDRESS, JAVA_LONG);
                call("audio_set_callbacks", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS),
                        player, callback("sound", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT, JAVA_LONG)),
                        callback("pause", event), callback("resume", event), callback("flush", event), NIL, NIL);
                call("audio_set_format", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT, JAVA_INT),
                        player, ARENA.allocateFrom("S16N"), 48000, 2);
                call("video_set_callbacks", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS),
                        player, callback("lock", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS)),
                        NIL, callback("display", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS)), NIL);
                call("video_set_format", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT),
                        player, ARENA.allocateFrom("RV32"), width, height, width * 4);
                if ((int)call("media_player_play", FunctionDescriptor.of(JAVA_INT, ADDRESS), player) != 0)
                    throw new IllegalStateException("Play failed");
                await(() -> positionMs(player) >= 1000);
                var setPause = FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT);
                var setTime = FunctionDescriptor.ofVoid(ADDRESS, JAVA_LONG);
                call("media_player_set_pause", setPause, player, 1);
                Thread.sleep(450);
                call("media_player_set_pause", setPause, player, 0);
                await(() -> positionMs(player) >= 3050);
                signal('S');
                call("media_player_set_time", setTime, player, 8000L);
                await(() -> positionMs(player) >= 11050);
                // The whole clip may already be buffered. Test the actual pipe refusal explicitly,
                // then stop unconditionally without waiting for another VLC read.
                synchronized (DecoderProbe.class) {
                    signal('X');
                    if (read(NIL, frame, 1) != -1 || !REFUSED.get()) throw new IOException("Access retained");
                }
            } finally {
                call("media_player_stop", FunctionDescriptor.ofVoid(ADDRESS), player);
                call("media_player_release", FunctionDescriptor.ofVoid(ADDRESS), player);
            }
        } finally {
            call("media_release", FunctionDescriptor.ofVoid(ADDRESS), media);
        }
    }

    public static void main(String[] args) throws Throwable {
        if (args.length != 4 || ADDRESS.byteSize() != 8) throw new IllegalArgumentException();
        size = Long.parseLong(args[2]);
        width = args[3].equals("hd") ? 1920 : 160;
        height = width * 9 / 16;
        pixels = new byte[width * height * 4];
        frame = ARENA.allocate(pixels.length, 64);
        Path binary = Path.of(args[0]);
        if (!binary.isAbsolute()) throw new IllegalArgumentException();
        IsolationChecks.verify(binary, Path.of(args[1]));
        library = SymbolLookup.libraryLookup(binary.toString(), ARENA);
        var version = (MemorySegment)call("get_version", FunctionDescriptor.of(ADDRESS));
        var name = version.reinterpret(128).getString(0).split(" ")[0];
        if (!name.startsWith("3.") || Runtime.Version.parse(name).compareTo(Runtime.Version.parse("3.0.24")) < 0)
            throw new IllegalStateException("Requires LibVLC 3.0.24+ within the 3.x ABI");
        System.err.println("libVLC " + name);
        clock = LINK.downcallHandle(library.find("libvlc_clock").orElseThrow(), FunctionDescriptor.of(JAVA_LONG));
        calibrate();
        String[] flags = {"--no-sub-autodetect-file", "--no-metadata-network-access", "--no-video-title-show",
                "--avcodec-hw=none", "--ignore-config", "--quiet"};
        var argv = ARENA.allocate(ADDRESS, flags.length);
        for (int i = 0; i < flags.length; ++i) argv.setAtIndex(ADDRESS, i, ARENA.allocateFrom(flags[i]));
        var vlc = (MemorySegment)call("new", FunctionDescriptor.of(ADDRESS, JAVA_INT, ADDRESS), flags.length, argv);
        if (vlc.equals(NIL)) throw new IllegalStateException("LibVLC setup failed");
        try { play(vlc); }
        finally { call("release", FunctionDescriptor.ofVoid(ADDRESS), vlc); }
        if (FAILED.get() || CLOSED.get() != 1) throw new IllegalStateException("Callback failure");
    }
}
