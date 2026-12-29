package app.pixroost.desktop.video.mp4;

import app.pixroost.sources.folder.data.FolderVideo;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class Mp4ProfileTest {
    // Parameter sets and AudioSpecificConfig from FFmpeg, using the sync spike's x264 and AAC settings.
    private static final String SMALL = "0142c01effe100236742c01eda0280bfe5c044000003000400000300"
            + "f19a8003d090007a13924801e2c5d401000468ce3c80";
    private static final String HD = "0142c028ffe100246742c028da01e0089f970110000003001000000303"
            + "c66a000f424001e84e4920078c195001000468ce3c80";
    private static final String AAC = "0380808025000200048080801740150000000001f4000001f400"
            + "0580808005119056e500068080800102";
    private static final int UNITY = 65536;
    private static final int BLOCK = 1 << 20;
    private static final int VIDEO_BYTES = 30 * 100;
    private static final int AUDIO_BYTES = 48 * 10;

    @Test
    public void acceptsFastStartAndShortReads() throws IOException {
        var source = new Source(clip(true, true, VIDEO_BYTES), 3);
        var profile = Mp4Profile.inspect(source);
        assertEquals(1920, profile.width());
        assertEquals(1080, profile.height());
        assertEquals(1000, profile.durationMs());
        assertTrue(profile.audio());
        assertTrue(source.validated);
        assertTrue(source.reads < 600);
    }

    @Test
    public void skipsMediaAndReusesVerifiedBytes() throws IOException {
        var source = new Source(clip(false, false, 30 * 100_000), BLOCK);
        var profile = Mp4Profile.inspect(source);
        assertEquals(640, profile.width());
        assertEquals(360, profile.height());
        assertFalse(profile.audio());
        assertEquals(2, source.reads);
    }

    @Test
    public void rejectsReferencesPlaylistsAndOtherTracks() {
        reject("#EXTM3U".getBytes(StandardCharsets.US_ASCII));
        for (String[] types : new String[][] {
                {"ftyp", "moof"}, {"free", "rmra"}, {"udta", "mvex"}, {"edts", "tref"},
                {"url ", "urn "}, {"vide", "subt"}, {"soun", "text"}, {"avcC", "hvcC"},
                {"mp4a", "enca"}, {"btrt", "sinf"}, {"pasp", "pssh"}, {"\u00a9too", "covr"}
        }) {
            var bytes = clip(true, true, VIDEO_BYTES);
            int index = find(bytes, types[0]);
            ByteBuffer.wrap(bytes).position(index).put(text(types[1]));
            reject(bytes);
        }
        reject(change("url ", 4, 0));
        reject(change("dref", 8, 2));
        reject(change("mp4a", 8, 2));
        reject(change("stsd", 8, 2));
    }

    @Test
    public void rejectsMalformedBoundariesAndTables() {
        for (String type : new String[] {"moov", "trak", "url ", "avcC", "esds", "mdat"}) {
            reject(change(type, -4, -1));
            reject(change(type, -4, 7));
        }
        reject(change("moov", -4, 5 * BLOCK));
        reject(change("stco", 12, 4));
        reject(change("stsc", 20, 2));
        reject(change("stsz", 8, Integer.MAX_VALUE));
        reject(change("stts", 12, -1));
        reject(change("mvhd", 16, 0));
        reject(change("elst", 16, 1));
        var bytes = clip(true, true, VIDEO_BYTES);
        reject(Arrays.copyOf(bytes, bytes.length - 1));
        reject(Arrays.copyOf(bytes, bytes.length + 1));
    }

    @Test
    public void rejectsOverlapsAndGapsBetweenTracks() {
        for (int delta : new int[] {-1, 1}) {
            byte[] bytes = clip(true, true, VIDEO_BYTES);
            int second = find(bytes, "stco") + 16;
            var data = ByteBuffer.wrap(bytes);
            data.putInt(second, data.getInt(second) + delta);
            reject(bytes);
        }
    }

    @Test
    public void rejectsCodecAndRateMismatches() {
        reject(change("avcC", 4, 0x016ec028));
        reject(change("avcC", 12, 0x676ec028));
        reject(change("avcC", 16, 0));
        reject(change("esds", 39, 0x299056e5));
        reject(change("esds", 15, 0x40048080));
        reject(change("stts", 16, 256));
        reject(change("tkhd", 80, 1921 * UNITY));
    }

    @Test
    public void failsOnPrematureEndOrZeroProgress() {
        for (int result : new int[] {0, -1}) {
            var source = new Source(clip(true, false, VIDEO_BYTES), result);
            assertThrows(IOException.class, () -> Mp4Profile.inspect(source));
            assertEquals(1, source.reads);
        }
    }

    private static void reject(byte[] bytes) {
        assertThrows(UnsupportedOperationException.class, () -> Mp4Profile.inspect(new Source(bytes, BLOCK)));
    }

    @Test
    public void rejectsRotatedTrackRatherThanShowingItSideways() {
        var bytes = clip(true, true, VIDEO_BYTES);
        ByteBuffer.wrap(bytes).position(find(bytes, "tkhd") + 44)
                .putInt(0).putInt(UNITY).putInt(0).putInt(-UNITY).putInt(0);
        reject(bytes);
    }

    private static byte[] change(String type, int relative, int value) {
        byte[] bytes = clip(true, true, VIDEO_BYTES);
        ByteBuffer.wrap(bytes).putInt(find(bytes, type) + relative, value);
        return bytes;
    }

    private static int find(byte[] bytes, String type) {
        int index = new String(bytes, StandardCharsets.ISO_8859_1).indexOf(type);
        assertTrue(type, index >= 4);
        return index;
    }

    private static final class Source implements FolderVideo {
        private final byte[] bytes;
        private final int limit;
        private int reads;
        private boolean validated;

        Source(byte[] bytes, int limit) {
            this.bytes = bytes;
            this.limit = limit;
        }

        public long getSize() {
            return bytes.length;
        }

        public int read(long offset, ByteBuffer destination) {
            reads++;
            if (limit <= 0) return limit;
            int count = Math.min(Math.min(limit, destination.remaining()), bytes.length - (int) offset);
            destination.put(bytes, (int) offset, count);
            return count;
        }

        public void validate() {
            validated = true;
        }

        public void close() {
            fail("Borrowed source closed");
        }
    }

    // Sample contents are intentionally opaque. Only table layout and declared codec parameters matter.
    private static byte[] clip(boolean fast, boolean audio, int videoBytes) {
        byte[] prefix = join(box("ftyp", text("isom"), ints(512), text("isomiso2avc1mp41")), box("free"));
        int payload = videoBytes + (audio ? AUDIO_BYTES : 0);
        int start = prefix.length + 8;
        if (fast) start += movie(audio, start, videoBytes).length;
        byte[] movie = movie(audio, start, videoBytes);
        var output = ByteBuffer.allocate(prefix.length + 8 + payload + movie.length).put(prefix);
        if (fast) output.put(movie);
        output.putInt(payload + 8).put(text("mdat"));
        output.position(output.position() + payload);
        if (!fast) output.put(movie);
        return output.array();
    }

    private static byte[] movie(boolean audio, int start, int videoBytes) {
        byte[] matrix = ints(UNITY, 0, 0, 0, UNITY, 0, 0, 0, 1 << 30);
        byte[] header = box("mvhd", ints(0, 0, 0, 1000, 1000, UNITY, 1 << 24, 0, 0), matrix, new byte[24], ints(3));
        byte[] label = box("\u00a9too", box("data", ints(1, 0), text("Lavf")));
        byte[] metadata = box("udta", box("meta", ints(0), handler("mdir"), box("ilst", label)));
        return box("moov", header, track(false, start, videoBytes, matrix, audio),
                audio ? track(true, start + videoBytes / 2, AUDIO_BYTES, matrix, false) : new byte[0], metadata);
    }

    private static byte[] track(boolean audio, int start, int size, byte[] matrix, boolean hd) {
        int width = audio ? 0 : (hd ? 1920 : 640);
        int height = audio ? 0 : (hd ? 1080 : 360);
        byte[] header = box("tkhd", ints(3, 0, 0, audio ? 2 : 1, 0, 1000), new byte[16], matrix,
                ints(width * UNITY, height * UNITY));
        byte[] edit = box("edts", box("elst", ints(0, 1, 1000, audio ? 1024 : 0, UNITY)));
        byte[] clock = box("mdhd", ints(0, 0, 0, audio ? 48000 : 15360, audio ? 49024 : 15360, 0));
        byte[] mediaHeader = audio ? box("smhd", ints(0, 0)) : box("vmhd", ints(1, 0, 0));
        byte[] refs = box("dinf", box("dref", ints(0, 1), box("url ", ints(1))));
        byte[] entry = audio
                ? box("mp4a", ints(0, 1, 0, 0, 0x20010, 0, 48000 << 16), box("esds", ints(0), hex(AAC)))
                : box("avc1", ints(0, 1), new byte[16], ints(width << 16 | height), new byte[12],
                        new byte[] {0, 1}, new byte[36], box("avcC", hex(hd ? HD : SMALL)),
                        box("pasp", ints(1, 1)), box("btrt", new byte[12]));
        int count = audio ? 48 : 30;
        byte[] timing = audio ? ints(0, 2, 47, 1024, 1, 896) : ints(0, 1, 30, 512);
        byte[] sync = audio ? new byte[0] : box("stss", ints(0, 1, 1));
        byte[] offsets = hd ? ints(0, 2, start, start + size / 2 + AUDIO_BYTES) : ints(0, 1, start);
        byte[] roll = audio ? join(box("sgpd", ints(1 << 24), text("roll"), ints(2, 1), hex("ffff")),
                box("sbgp", ints(0), text("roll"), ints(1, count, 1))) : new byte[0];
        byte[] sizes = ints(0, size / count, count);
        if (audio) {
            int[] variable = new int[count];
            Arrays.fill(variable, size / count);
            variable[0]++;
            variable[count - 1]--;
            sizes = join(ints(0, 0, count), ints(variable));
        }
        byte[] table = box("stbl", box("stsd", ints(0, 1), entry), box("stts", timing), sync,
                box("stsc", ints(0, 1, 1, hd ? count / 2 : count, 1)), box("stsz", sizes),
                box("stco", offsets), roll);
        byte[] info = box("minf", mediaHeader, refs, table);
        return box("trak", header, edit, box("mdia", clock, handler(audio ? "soun" : "vide"), info));
    }

    private static byte[] handler(String type) {
        return box("hdlr", ints(0, 0), text(type), new byte[12]);
    }

    private static byte[] hex(String value) {
        return HexFormat.of().parseHex(value);
    }

    private static byte[] text(String value) {
        return value.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static byte[] ints(int... values) {
        var data = ByteBuffer.allocate(values.length * 4);
        for (int value : values) data.putInt(value);
        return data.array();
    }

    private static byte[] box(String name, byte[]... children) {
        byte[] data = join(children);
        return join(ints(data.length + 8), text(name), data);
    }

    private static byte[] join(byte[]... parts) {
        var output = new ByteArrayOutputStream();
        for (var part : parts) output.writeBytes(part);
        return output.toByteArray();
    }
}
