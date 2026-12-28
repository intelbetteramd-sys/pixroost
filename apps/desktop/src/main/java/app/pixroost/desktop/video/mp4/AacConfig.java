package app.pixroost.desktop.video.mp4;

import static app.pixroost.desktop.video.mp4.Mp4Box.require;

/** MPEG-4 Audio with a local elementary stream, no URL, dependency, SBR or parametric stereo. */
final class AacConfig {
    private AacConfig() {}

    static void check(Mp4Box entry, long id, long scale) {
        entry.expect(0);
        entry.expect(1);
        entry.expect(0);
        entry.expect(0);
        require(entry.u16() == 2 && entry.u16() == 16);
        entry.expect(0);
        require(entry.u16() == scale && entry.u16() == 0);

        var esds = entry.full("esds");
        var stream = descriptor(esds, 3);
        esds.end();
        require(stream.u16() == id && stream.u8() == 0);
        var decoder = descriptor(stream, 4);
        require(decoder.u16() == 0x4015);
        decoder.skip(11);
        var config = descriptor(decoder, 5);
        decoder.end();
        int flags = config.u16();
        require((flags >>> 11) == 2 && (flags & 7) == 0);
        int channels = (flags >>> 3) & 15;
        require(channels == 1 || channels == 2);
        int frequency = (flags >>> 7) & 15;
        require((frequency == 3 && scale == 48000) || (frequency == 4 && scale == 44100));
        // FFmpeg optionally signals an explicit absent SBR sync extension.
        if (config.left() != 0) require(config.u16() == 0x56e5 && config.u8() == 0);
        config.end();
        var sync = descriptor(stream, 6);
        require(sync.u8() == 2);
        sync.end();
        stream.end();
        if (entry.next("btrt")) require(entry.box("btrt").left() == 12);
        entry.end();
    }

    private static Mp4Box descriptor(Mp4Box parent, int tag) {
        require(parent.u8() == tag);
        int length = 0;
        for (int i = 0; i < 4; i++) {
            int value = parent.u8();
            length = (length << 7) | (value & 127);
            if (value < 128) return parent.take(length);
        }
        throw new UnsupportedOperationException();
    }
}
