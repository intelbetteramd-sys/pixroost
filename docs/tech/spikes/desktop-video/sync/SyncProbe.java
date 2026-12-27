import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

// Only the generated clip is accepted here. Production folder validation has its own integration tests.
public final class SyncProbe {
    private final int width;
    private static final List<Integer> EXPECTED = List.of(0, 1, 2, 8, 9, 10);
    private final List<Integer> ids = new ArrayList<>();
    private boolean reset, calibrated;
    private int clocks;
    private long rtt, delayed;

    private final boolean stress;

    SyncProbe(int width, boolean stress) {
        this.width = width;
        this.stress = stress;
    }
    private static final long MS = 1_000_000;
    private final List<Long> video = new ArrayList<>();
    private boolean bright, paused, sought, revoked;
    private int reads, denials, frames, packets, flushes;
    private long pauseStart, resume, seek;
    private long pauseHits, lastFrame;
    private final List<Long> gaps = new ArrayList<>();
    private int queued;

    private void serve(FileChannel file, AudioSink sink) throws Exception {
        var in = new DataInputStream(new BufferedInputStream(System.in));
        var out = new DataOutputStream(new FileOutputStream(FileDescriptor.out));
        byte[] block = new byte[65536];
        byte[] pixels = new byte[width * (width * 9 / 16) * 4];
        byte[] previous = new byte[pixels.length];
        for (int event; (event = in.read()) != -1;) {
            if (calibrated && (event == 'C' || event == 'T')) throw new IOException("Duplicate calibration");
            if (!calibrated && event != 'C' && event != 'T') throw new IOException("Missing calibration");
            if (revoked && event != 'R') throw new IOException("Output after revoke");
            switch (event) {
                case 'C' -> {
                    if (clocks >= 16) throw new IOException("Unexpected calibration");
                    clocks++;
                    out.writeLong(System.nanoTime());
                    out.flush();
                }
                case 'T' -> {
                    calibrated = true;
                    rtt = in.readLong();
                    if (clocks != 16 || rtt < 0 || rtt > 10 * MS) throw new IOException("Clock uncertainty");
                }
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
                    if (paused) {
                        // A frame already in flight at P must not be presented. Reject continuing playback.
                        if (!Arrays.equals(previous, pixels) && (++queued > 1 || now - pauseStart > 100 * MS))
                            throw new IOException("Advancing video on pause");
                        byte[] swap = previous;
                        previous = pixels;
                        pixels = swap;
                        continue;
                    }
                    if (lastFrame != 0) gaps.add(now - lastFrame);
                    lastFrame = now;
                    int row = pixels.length / 2;
                    boolean high = (pixels[row + 4 * (width / 2)] & 255) > 160;
                    if (high && !bright) {
                        if (sought && !reset) throw new IOException("Marker before decoder flush");
                        video.add(now);
                        int id = 0;
                        for (int bit = 0; bit < 4; ++bit) {
                            int x = (bit < 2 ? 1 + 2 * bit : 3 + 2 * bit) * width / 10;
                            if ((pixels[row + 4 * x] & 255) > 160) id |= 1 << bit;
                        }
                        ids.add(id);
                    }
                    byte[] swap = previous;
                    previous = pixels;
                    pixels = swap;
                    bright = high;
                    frames++;
                }
                case 'A' -> {
                    int count = in.readInt();
                    long deadline = in.readLong();
                    long lead = deadline - System.nanoTime();
                    if (count < 1 || count > 8192 || lead < -2_000 * MS || lead > 2_000 * MS)
                        throw new IOException("Invalid audio header");
                    byte[] audio = new byte[count * 4];
                    in.readFully(audio);
                    if (stress && delayed == 0 && lead > 200 * MS && !sought) {
                        // Hold one real packet for 150 ms. Its due time must not drift with the delivery delay.
                        Thread.sleep(150);
                        delayed = lead - (deadline - System.nanoTime());
                    }
                    if (!sought || reset) sink.enqueue(audio, deadline);
                    packets++;
                }
                case 'F' -> { sink.flush(); flushes++; if (sought) reset = true; }
                case 'P' -> {
                    if (paused || pauseStart != 0 || video.size() != 1) throw new IOException("Unexpected pause");
                    sink.pause();
                    paused = true;
                    pauseStart = System.nanoTime();
                    pauseHits = sink.hits().size();
                }
                case 'U' -> {
                    resume = System.nanoTime();
                    if (!paused || pauseHits != sink.hits().size()) throw new IOException("Playback during pause");
                    lastFrame = 0;
                    paused = false;
                    sink.resume();
                }
                case 'S' -> {
                    if (sought || paused || resume == 0 || video.size() != 3) throw new IOException("Unexpected seek");
                    lastFrame = 0;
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

    private void report(List<AudioSink.Hit> sound, List<Integer> audioIds) {
        System.err.println("width=" + width + " rtt_us=" + rtt / 1000 + " delayed_ms=" + delayed / MS +
                " video_ids=" + ids + " audio_ids=" + audioIds);
        if (!ids.equals(EXPECTED) || !audioIds.equals(EXPECTED) || !reset || clocks != 16 || (stress && delayed < 140 * MS))
            throw new IllegalStateException("Missing marker ID, calibration, delay test or seek flush");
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
        Collections.sort(gaps);
        double seconds = gaps.stream().mapToLong(Long::longValue).sum() / 1e9;
        System.err.printf(Locale.ROOT, "fps=%.2f gap_p95_ms=%.2f gap_max_ms=%.2f%n", gaps.size() / seconds,
                gaps.get((int)Math.ceil(gaps.size() * 0.95) - 1) / 1e6, gaps.getLast() / 1e6);
        if (sound.get(2).epoch() == sound.get(3).epoch()) throw new IllegalStateException("Missing reset");
    }

    public static void main(String[] args) throws Exception {
        var test = new SyncProbe(args[2].equals("hd") ? 1920 : 160, args[3].equals("stress"));
        try (FileChannel clip = FileChannel.open(Path.of(args[0]), StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
             AudioSink sink = new AudioSink(args[1].equals("device"))) {
            test.serve(clip, sink);
            test.report(sink.hits(), sink.ids());
            if (!test.stress && sink.skippedSamples() > 0)
                throw new IllegalStateException("PCM samples lost under normal load");
        }
    }
}
