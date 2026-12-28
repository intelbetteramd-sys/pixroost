package app.pixroost.desktop.video.worker;

/** No paths, arbitrary object types, pointers or allocations requested by the child. Big-endian headers. */
public final class VideoWire {
    public static final int CLOCK = 'C', READY = 'T', READ = 'R', AUDIO = 'A', TIME = 'P', END = 'E';
    public static final int FRAME = 0x50584631;
    public static final int MAX_READ = 64 * 1024;
    public static final int MAX_SAMPLES = 8192;
    public static final int SAMPLE_BYTES = 4;
    public static final int RATE = 48000;
    public static final int CLOCK_ROUNDS = 16;
    public static final long RTT_LIMIT_NS = 20_000_000;
    private VideoWire() {}
}
