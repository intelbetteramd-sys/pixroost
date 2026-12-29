package app.pixroost.desktop.video.mp4;

import app.pixroost.sources.folder.data.FolderVideo;

import java.io.IOException;
import java.nio.BufferUnderflowException;

import static app.pixroost.desktop.video.mp4.Mp4Box.require;
import static app.pixroost.desktop.video.mp4.Mp4Constants.AAC_FRAME;
import static app.pixroost.desktop.video.mp4.Mp4Constants.MILLIS;
import static app.pixroost.desktop.video.mp4.Mp4Constants.UNITY;

/** Declared MP4 playback parameters. Admission does not authenticate the compressed samples. */
public final class Mp4Profile {
    private final int width;
    private final int height;
    private final boolean audio;
    private final long durationMs;
    private final long lastFrameMs;

    private Mp4Profile(Track video, boolean audio, long durationMs) {
        width = video.width;
        height = video.height;
        this.audio = audio;
        this.durationMs = durationMs;
        lastFrameMs = video.samples.lastSampleMs();
    }

    /** Inspects a borrowed source. The caller retains ownership, including on format rejection. */
    public static Mp4Profile inspect(FolderVideo video) throws IOException {
        try {
            return new Mp4Input(video).inspect();
        } catch (BufferUnderflowException malformed) {
            throw new UnsupportedOperationException("Truncated MP4 field", malformed);
        }
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public boolean audio() {
        return audio;
    }

    // The last millisecond of a clip can fall after its final presentation timestamp.
    public long lastFrameMs() { return lastFrameMs; }

    public long durationMs() {
        return durationMs;
    }

    static Mp4Profile parse(Mp4Box movie, long start, long end) {
        var header = movie.full("mvhd");
        require(header.left() == 96);
        var clock = clock(header);
        header.expect(UNITY);
        require(header.u16() == 256);
        header.skip(10);
        identity(header);
        header.skip(24);
        require(header.u32() > 0);

        var video = track(movie.box("trak"), clock, false);
        Track audio = movie.next("trak") ? track(movie.box("trak"), clock, true) : null;
        if (audio != null) require(audio.id != video.id);
        if (movie.next("udta")) metadata(movie.box("udta"));
        movie.end();
        Mp4Samples.verify(start, end, video.samples, audio == null ? null : audio.samples);
        long millis = clock.duration * MILLIS / clock.scale;
        require(millis > 0);
        return new Mp4Profile(video, audio != null, millis);
    }

    private record Clock(long scale, long duration) {}
    private record Track(long id, int width, int height, Mp4Samples samples) {}

    private static Clock clock(Mp4Box header) {
        header.skip(8);
        long scale = header.u32();
        long duration = header.u32();
        require(scale > 0 && scale <= Integer.MAX_VALUE && duration > 0 && duration < Integer.MAX_VALUE);
        return new Clock(scale, duration);
    }

    private static void identity(Mp4Box header) {
        header.expect(UNITY);
        header.expect(0);
        header.expect(0);
        header.expect(0);
        header.expect(UNITY);
        header.expect(0);
        header.expect(0);
        header.expect(0);
        header.expect(1 << 30);
    }

    private static Track track(Mp4Box track, Clock movie, boolean audio) {
        var header = track.box("tkhd");
        header.expect(3);
        header.skip(8);
        long id = header.u32();
        require(id > 0 && id <= 65535);
        header.expect(0);
        header.expect(movie.duration);
        header.skip(16);
        identity(header);
        int width = header.u16();
        require(header.u16() == 0);
        int height = header.u16();
        require(header.u16() == 0);
        header.end();
        if (audio) require(width == 0 && height == 0);

        long delay = track.next("edts") ? edit(track.box("edts"), movie.duration, audio) : 0;
        var media = track.single("mdia");
        var mdhd = media.full("mdhd");
        var clock = clock(mdhd);
        require(mdhd.left() == 4 && clock.duration > delay);
        // FFmpeg rounds presentation duration to whole movie ticks.
        long difference = (clock.duration - delay) * movie.scale - movie.duration * clock.scale;
        require(Math.abs(difference) < clock.scale);
        handler(media, audio ? "soun" : "vide");
        var info = media.single("minf");
        if (audio) {
            var smhd = info.full("smhd");
            smhd.expect(0);
            smhd.end();
        } else {
            var vmhd = info.box("vmhd");
            vmhd.expect(1);
            require(vmhd.left() == 8);
        }
        references(info.box("dinf"));
        var table = info.single("stbl");
        var description = table.full("stsd");
        description.expect(1);
        if (audio) {
            AacConfig.check(description.single("mp4a"), id, clock.scale);
        } else {
            AvcConfig.check(description.single("avc1"), width, height);
        }
        return new Track(id, width, height, new Mp4Samples(table, audio, clock.scale, clock.duration));
    }

    private static long edit(Mp4Box edits, long duration, boolean audio) {
        var edit = edits.full("elst");
        edits.end();
        edit.expect(1);
        edit.expect(duration);
        long delay = edit.u32();
        require(delay == 0 || (audio && delay == AAC_FRAME));
        edit.expect(UNITY);
        edit.end();
        return delay;
    }

    private static void references(Mp4Box info) {
        var references = info.full("dref");
        info.end();
        references.expect(1);
        var url = references.single("url ");
        url.expect(1);
        url.end();
    }

    private static void handler(Mp4Box parent, String type) {
        var handler = parent.full("hdlr");
        handler.expect(0);
        require(handler.type().equals(type));
        handler.skip(12);
        require(handler.left() <= 256);
    }

    // Only the muxer's encoder label is permitted, never arbitrary iTunes atoms such as covr.
    private static void metadata(Mp4Box user) {
        var meta = user.full("meta");
        user.end();
        handler(meta, "mdir");
        var label = meta.single("ilst").single("\u00a9too").single("data");
        label.expect(1);
        label.expect(0);
        require(label.left() <= 128);
        while (label.left() > 0) {
            int value = label.u8();
            require(value >= 32 && value < 127);
        }
    }
}
