// Standalone probe, JDK 25 on x64. Only use the generated, silent 70-second MP4 fixture.
import java.lang.foreign.*;
import java.lang.invoke.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import static java.lang.foreign.ValueLayout.*;

public final class VideoReadProbe {
    // All callback stubs and the frame live until this short-lived process exits.
    static final Arena ARENA = Arena.global();
    static final Linker LINK = Linker.nativeLinker();
    static final MemorySegment NIL = MemorySegment.NULL;
    static final MemorySegment FRAME = ARENA.allocate(320 * 180 * 4, 64);
    static final AtomicInteger reads = new AtomicInteger(), seeks = new AtomicInteger();
    static final AtomicInteger frames = new AtomicInteger(), closes = new AtomicInteger();
    static SymbolLookup library;
    static FileChannel input;
    static volatile boolean allowed = true, refused;

    static Object call(String name, FunctionDescriptor type, Object... args) throws Throwable {
        var address = library.find("libvlc_" + name).orElseThrow();
        return LINK.downcallHandle(address, type).invokeWithArguments(args);
    }

    static MemorySegment callback(String method, FunctionDescriptor type) throws Exception {
        var target = MethodHandles.lookup().findStatic(VideoReadProbe.class, method, type.toMethodType());
        return LINK.upcallStub(target, type, ARENA);
    }

    static int open(MemorySegment opaque, MemorySegment context, MemorySegment size) {
        try {
            context.reinterpret(ADDRESS.byteSize()).set(ADDRESS, 0, opaque);
            size.reinterpret(8).set(JAVA_LONG, 0, input.size());
            return 0;
        } catch (Throwable failure) { return -1; }
    }

    static long read(MemorySegment context, MemorySegment buffer, long length) {
        if (!allowed) {
            refused = true;
            return -1;
        }
        try {
            reads.incrementAndGet();
            java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L); // Simulate storage latency.
            int n = input.read(buffer.reinterpret(Math.min(length, 65536)).asByteBuffer());
            if (!allowed) {
                refused = true;
                return -1;
            }
            return Math.max(n, 0);
        } catch (Throwable failure) { return -1; }
    }

    static int seek(MemorySegment context, long offset) {
        try {
            if (!allowed) {
                refused = true;
                return -1;
            }
            if (offset < 0 || offset > input.size()) return -1;
            seeks.incrementAndGet();
            input.position(offset);
            return 0;
        } catch (Throwable failure) { return -1; }
    }

    static void close(MemorySegment context) { closes.incrementAndGet(); }

    static MemorySegment lock(MemorySegment context, MemorySegment planes) {
        try { planes.reinterpret(ADDRESS.byteSize()).set(ADDRESS, 0, FRAME); }
        catch (Throwable failure) { Runtime.getRuntime().halt(3); }
        return NIL;
    }

    static void display(MemorySegment context, MemorySegment picture) { frames.incrementAndGet(); }

    static void await(BooleanSupplier condition) throws Exception {
        long end = System.nanoTime() + 10_000_000_000L;
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > end) throw new IllegalStateException("Media timed out");
            Thread.sleep(25);
        }
    }

    static void play(MemorySegment vlc) throws Throwable {
        var media = (MemorySegment) call("media_new_callbacks",
                FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS),
                vlc, callback("open", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS)),
                callback("read", FunctionDescriptor.of(JAVA_LONG, ADDRESS, ADDRESS, JAVA_LONG)),
                callback("seek", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_LONG)),
                callback("close", FunctionDescriptor.ofVoid(ADDRESS)), ARENA.allocate(8));
        if (media.equals(NIL)) throw new IllegalStateException("Media not created");
        try {
            call("media_add_option", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS), media, ARENA.allocateFrom(":demux=mp4"));
            var player = (MemorySegment) call("media_player_new_from_media", FunctionDescriptor.of(ADDRESS, ADDRESS), media);
            if (player.equals(NIL)) throw new IllegalStateException("Player not created");
            try {
                call("video_set_callbacks", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS),
                        player, callback("lock", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS)),
                        NIL, callback("display", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS)), NIL);
                call("video_set_format", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT),
                        player, ARENA.allocateFrom("RV32"), 320, 180, 1280);
                if ((int) call("media_player_play", FunctionDescriptor.of(JAVA_INT, ADDRESS), player) != 0)
                    throw new IllegalStateException("Playback failed");
                await(() -> frames.get() >= 3);
                call("media_player_set_pause", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT), player, 1);
                Thread.sleep(250);
                int before = frames.get();
                int beforeSeek = seeks.get();
                call("media_player_set_time", FunctionDescriptor.ofVoid(ADDRESS, JAVA_LONG), player, 60000L);
                call("media_player_set_pause", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT), player, 0);
                await(() -> seeks.get() > beforeSeek);
                int afterSeek = frames.get();
                await(() -> frames.get() >= Math.max(before, afterSeek) + 4);
                long time = (long) call("media_player_get_time", FunctionDescriptor.of(JAVA_LONG, ADDRESS), player);
                System.out.printf("frames=%d reads=%d seeks=%d initial_seeks=%d time_ms=%d%n",
                        frames.get(), reads.get(), seeks.get(), beforeSeek, time);
                if (time < 59000 || time > 62000 || seeks.get() <= beforeSeek)
                    throw new IllegalStateException("Seek failed");
                allowed = false;
                call("media_player_set_time", FunctionDescriptor.ofVoid(ADDRESS, JAVA_LONG), player, 1000L);
                await(() -> refused);
            } finally {
                call("media_player_stop", FunctionDescriptor.ofVoid(ADDRESS), player);
                call("media_player_release", FunctionDescriptor.ofVoid(ADDRESS), player);
            }
        } finally {
            call("media_release", FunctionDescriptor.ofVoid(ADDRESS), media);
        }
    }

    public static void main(String[] args) throws Throwable {
        if (args.length != 2 || ADDRESS.byteSize() != 8) throw new IllegalArgumentException("libvlc3-path fixture.mp4");
        var path = Path.of(args[0]).toRealPath();
        library = SymbolLookup.libraryLookup(path, ARENA);
        var version = (MemorySegment) call("get_version", FunctionDescriptor.of(ADDRESS));
        var name = version.reinterpret(128).getString(0);
        if (!name.startsWith("3.") || Runtime.Version.parse(name.split(" ")[0]).compareTo(Runtime.Version.parse("3.0.24")) < 0)
            throw new IllegalArgumentException("Requires a patched LibVLC 3 (3.0.24+)");
        System.out.println("LibVLC " + name);
        String[] flags = {"--no-audio", "--file-caching=100", "--no-sub-autodetect-file", "--no-metadata-network-access",
                "--no-video-title-show", "--avcodec-hw=none", "--quiet"};
        var argv = ARENA.allocate(ADDRESS, flags.length);
        for (int i = 0; i < flags.length; ++i) argv.setAtIndex(ADDRESS, i, ARENA.allocateFrom(flags[i]));
        var vlc = (MemorySegment) call("new", FunctionDescriptor.of(ADDRESS, JAVA_INT, ADDRESS), flags.length, argv);
        if (vlc.equals(NIL)) throw new IllegalStateException("LibVLC setup failed");
        try (var file = FileChannel.open(Path.of(args[1]), StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            input = file;
            play(vlc);
        } finally {
            call("release", FunctionDescriptor.ofVoid(ADDRESS), vlc);
        }
        int stopped = frames.get();
        Thread.sleep(300);
        if (closes.get() != 1 || input.isOpen() || stopped != frames.get()) throw new IllegalStateException("Cleanup");
        System.out.println("access revoked; media closed once; channel closed; frames stopped");
    }
}
