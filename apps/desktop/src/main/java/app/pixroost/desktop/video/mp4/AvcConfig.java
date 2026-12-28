package app.pixroost.desktop.video.mp4;

import static app.pixroost.desktop.video.mp4.Mp4Box.require;
import static app.pixroost.desktop.video.mp4.Mp4Constants.BASELINE;
import static app.pixroost.desktop.video.mp4.Mp4Constants.HIGH;
import static app.pixroost.desktop.video.mp4.Mp4Constants.MAIN;
import static app.pixroost.desktop.video.mp4.Mp4Constants.MAX_CODED_HEIGHT;
import static app.pixroost.desktop.video.mp4.Mp4Constants.MAX_FPS;
import static app.pixroost.desktop.video.mp4.Mp4Constants.MAX_HEIGHT;
import static app.pixroost.desktop.video.mp4.Mp4Constants.MAX_WIDTH;

/** One out-of-band SPS/PPS pair, progressive square-pixel AVC with four-byte NAL lengths. */
final class AvcConfig {
    private AvcConfig() {}

    static void check(Mp4Box entry, int width, int height) {
        require(width > 0 && width <= MAX_WIDTH && height > 0 && height <= MAX_HEIGHT);
        entry.expect(0);
        entry.expect(1);
        entry.skip(16);
        require(entry.u16() == width && entry.u16() == height);
        entry.skip(12);
        require(entry.u16() == 1);
        entry.skip(36);
        var config = entry.box("avcC");
        require(config.u8() == 1);
        int profile = config.u8();
        int flags = config.u8();
        int level = config.u8();
        require((profile == BASELINE || profile == MAIN || profile == HIGH) && (flags & 3) == 0);
        require(level >= 10 && level <= 42 && config.u16() == 0xffe1);
        var sps = new AvcBits(config, 7);
        require(sps.read(8) == profile && sps.read(8) == flags && sps.read(8) == level);
        sequence(sps, profile, width, height);
        require(config.u8() == 1);
        picture(new AvcBits(config, 8), profile);
        if (profile == HIGH && config.left() != 0) config.expect(0xfdf8f800L);
        config.end();
        if (entry.next("pasp")) {
            var aspect = entry.box("pasp");
            aspect.expect(1);
            aspect.expect(1);
            aspect.end();
        }
        if (entry.next("btrt")) require(entry.box("btrt").left() == 12);
        entry.end();
    }

    private static void sequence(AvcBits bits, int profile, int width, int height) {
        require(bits.code() == 0);
        if (profile == HIGH) {
            require(bits.code() == 1 && bits.code() == 0 && bits.code() == 0);
            require(!bits.flag() && !bits.flag());
        }
        require(bits.code() <= 12);
        int order = bits.code();
        require(order == 2 || (order == 0 && bits.code() <= 12));
        require(bits.code() <= 16 && !bits.flag());
        int codedWidth = (bits.code() + 1) * 16;
        int codedHeight = (bits.code() + 1) * 16;
        require(codedWidth <= MAX_WIDTH && codedHeight <= MAX_CODED_HEIGHT && bits.flag());
        bits.flag();
        if (bits.flag()) {
            require(bits.code() == 0);
            codedWidth -= bits.code() * 2;
            require(bits.code() == 0);
            codedHeight -= bits.code() * 2;
        }
        require(width == codedWidth && height == codedHeight);
        if (bits.flag()) usability(bits);
        require(bits.trailing());
    }

    private static void usability(AvcBits bits) {
        if (bits.flag()) require(bits.read(8) == 1);
        if (bits.flag()) bits.flag();
        if (bits.flag()) {
            bits.read(4);
            if (bits.flag()) bits.read(24);
        }
        if (bits.flag()) {
            bits.code();
            bits.code();
        }
        if (bits.flag()) {
            long units = Integer.toUnsignedLong(bits.read(32));
            long scale = Integer.toUnsignedLong(bits.read(32));
            require(scale > 0 && scale <= 2 * units * MAX_FPS);
            bits.flag();
        }
        boolean nal = bufferModel(bits);
        boolean vcl = bufferModel(bits);
        if (nal || vcl) bits.flag();
        bits.flag();
        if (bits.flag()) {
            bits.flag();
            for (int i = 0; i < 6; i++) bits.code();
        }
    }

    private static boolean bufferModel(AvcBits bits) {
        if (!bits.flag()) return false;
        int count = bits.code();
        require(count <= 31);
        bits.read(8);
        for (int i = 0; i <= count; i++) {
            bits.code();
            bits.code();
            bits.flag();
        }
        bits.read(20);
        return true;
    }

    private static void picture(AvcBits bits, int profile) {
        require(bits.code() == 0 && bits.code() == 0);
        require(!bits.flag() || profile != BASELINE);
        bits.flag();
        require(bits.code() == 0);
        require(bits.code() <= 31 && bits.code() <= 31);
        bits.read(3);
        for (int i = 0; i < 3; i++) bits.code();
        bits.read(3);
        if (!bits.trailing()) {
            require(profile == HIGH);
            bits.flag();
            require(!bits.flag());
            bits.code();
        }
        require(bits.trailing());
    }
}
