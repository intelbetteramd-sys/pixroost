import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

// Only the generated clip is accepted here. Production folder validation has its own integration tests.
public final class SyncProbe {
    private static final int FRAME_BYTES = 160 * 90 * 4;
    private static final long MS = 1_000_000;
    private final List<Long> video = new ArrayList<>();
    private boolean bright, paused, sought, revoked;
    private int reads, denials, frames, packets, flushes;
    private long pauseStart, resume, seek;
    private long pauseFrames, pauseHits;

    private void serve(FileChannel file, AudioSink sink) throws Exception {
        var in = new DataInputStream(new BufferedInputStream(System.in));
        var out = new DataOutputStream(new FileOutputStream(FileDescriptor.out));
        byte[] block = new byte[65536];
        byte[] pixels = new byte[FRAME_BYTES];
        for (int event; (event = in.read()) != -1;) {
            if (revoked && event != 'R') throw new IOException("Output after revoke");
            switch (event) {
                case 'R' -> {
                    long pos = in.readLong();
                    int length = in.readInt();
                    if (pos < 0 || length < 1 || length > block.length) throw new IOException("Invalid read");
                    if (revoked) {
                        denials++;
                        out.writeInt(-1);
                    } else {
                        if (pos > file.size()) throw new IOException("Invalid offset");
                        int n = Math.max(0, file.read(ByteBuffer.wrap(block, 0, length), pos));
                        out.writeInt(n);
                        out.write(block, 0, n);
                        reads++;
                    }
                    out.flush();
                }
                case 'V' -> {
                    in.readFully(pixels);
                    long now = System.nanoTime();
                    boolean high = (pixels[FRAME_BYTES / 2 + 320] & 255) > 160;
                    if (high && !bright) video.add(now);
                    bright = high;
                    frames++;
                }
                case 'A' -> {
                    int count = in.readInt();
                    long delay = in.readLong();
                    if (count < 1 || count > 8192 || delay < -2_000_000 || delay > 2_000_000)
                        throw new IOException("Invalid audio header");
                    byte[] audio = new byte[count * 4];
                    in.readFully(audio);
                    sink.enqueue(audio, System.nanoTime() + delay * 1000);
                    packets++;
                }
                case 'F' -> { sink.flush(); flushes++; }
                case 'P' -> {
                    sink.pause();
                    paused = true;
                    pauseStart = System.nanoTime();
                    pauseFrames = frames;
                    pauseHits = sink.hits().size();
                }
                case 'U' -> {
                    resume = System.nanoTime();
                    if (!paused || pauseHits != sink.hits().size()) throw new IOException("Playback during pause");
                    paused = false;
                    sink.resume();
                }
                case 'S' -> {
                    sought = true;
                    seek = System.nanoTime();
                    sink.flush();
                }
                case 'X' -> {
                    revoked = true;
                    file.close();
                    sink.flush();
                }
                default -> throw new IOException("Unexpected decoder message");
            }
        }
    }

    private void report(List<AudioSink.Hit> sound) {
        System.err.printf("frames=%d packets=%d reads=%d denials=%d flushes=%d pause=%dms video=%d audio=%d%n",
                frames, packets, reads, denials, flushes, (resume - pauseStart) / MS, video.size(), sound.size());
        if (video.size() != 6 || sound.size() != 6 || !sought || paused || resume - pauseStart < 300 * MS ||
                !revoked || denials == 0 || flushes == 0 || reads == 0)
            throw new IllegalStateException("Incomplete playback");
        for (int i = 0; i < video.size(); ++i) {
            long delta = sound.get(i).time() - video.get(i);
            System.err.printf(Locale.ROOT, "marker=%d epoch=%d offset_ms=%.2f%n", i + 1, sound.get(i).epoch(), delta / 1e6);
            if ((video.get(i) >= seek) != (i >= 3) || (sound.get(i).time() >= seek) != (i >= 3)
                    || Math.abs(delta) > 120 * MS) throw new IllegalStateException("Marker out of range");
        }
        if (sound.get(2).epoch() == sound.get(3).epoch()) throw new IllegalStateException("Missing reset");
    }

    public static void main(String[] args) throws Exception {
        var test = new SyncProbe();
        try (FileChannel clip = FileChannel.open(Path.of(args[0]), StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
             AudioSink sink = new AudioSink(args[1].equals("device"))) {
            test.serve(clip, sink);
            test.report(sink.hits());
        }
    }
}
