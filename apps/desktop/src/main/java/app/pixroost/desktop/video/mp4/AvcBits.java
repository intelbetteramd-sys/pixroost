package app.pixroost.desktop.video.mp4;

import static app.pixroost.desktop.video.mp4.Mp4Box.require;
import static app.pixroost.desktop.video.mp4.Mp4Constants.MAX_PARAMETER_BYTES;

/** Bounded H.264 parameter set reader with emulation prevention removal. */
final class AvcBits {
    private final byte[] bytes;
    private int length;
    private int position;

    AvcBits(Mp4Box config, int type) {
        int size = config.u16();
        require(size > 1 && size <= MAX_PARAMETER_BYTES);
        var nal = config.take(size);
        require(nal.u8() == (0x60 | type));
        bytes = new byte[size];
        int zeros = 0;
        while (nal.left() > 0) {
            int value = nal.u8();
            if (zeros == 2) {
                require(value >= 3);
                if (value == 3) {
                    value = nal.u8();
                    require(value <= 3);
                    zeros = 0;
                }
            }
            bytes[length++] = (byte) value;
            zeros = value == 0 ? zeros + 1 : 0;
        }
    }

    boolean flag() {
        return read(1) != 0;
    }

    int read(int count) {
        require(position + count <= length * Byte.SIZE);
        int result = 0;
        for (int i = 0; i < count; i++) {
            int bit = (bytes[position / 8] >> (7 - position % 8)) & 1;
            result = (result << 1) | bit;
            position++;
        }
        return result;
    }

    int code() {
        int zeros = 0;
        while (!flag()) require(++zeros <= 24);
        return (1 << zeros) - 1 + read(zeros);
    }

    boolean trailing() {
        int remaining = length * 8 - position;
        return remaining > 0 && remaining <= 8 && (bytes[length - 1] & ((1 << remaining) - 1)) == 1 << (remaining - 1);
    }
}
