package app.pixroost.desktop.video.mp4;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import static app.pixroost.desktop.video.mp4.Mp4Constants.HEADER;

/** A forward-only cursor. Each child has its own hard end, including descriptor payloads. */
final class Mp4Box {
    private final ByteBuffer data;

    Mp4Box(byte[] bytes) {
        this(ByteBuffer.wrap(bytes));
    }

    private Mp4Box(ByteBuffer data) {
        this.data = data;
    }

    static void require(boolean valid) {
        if (!valid) throw new UnsupportedOperationException("Unsupported MP4");
    }

    int left() {
        return data.remaining();
    }

    void end() {
        require(left() == 0);
    }

    int u8() {
        return Byte.toUnsignedInt(data.get());
    }

    int u16() {
        return Short.toUnsignedInt(data.getShort());
    }

    long u32() {
        return Integer.toUnsignedLong(data.getInt());
    }

    long offset(boolean wide) {
        return wide ? data.getLong() : u32();
    }

    void expect(long value) {
        require(u32() == value);
    }

    void skip(int size) {
        require(size >= 0 && size <= left());
        data.position(data.position() + size);
    }

    String type() {
        byte[] bytes = new byte[4];
        data.get(bytes);
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    boolean next(String type) {
        return left() >= HEADER && data.getInt(data.position() + 4)
                == ByteBuffer.wrap(type.getBytes(StandardCharsets.ISO_8859_1)).getInt();
    }

    Mp4Box take(long length) {
        require(length >= 0 && length <= left());
        var child = new Mp4Box(data.slice(data.position(), (int) length));
        skip((int) length);
        return child;
    }

    Mp4Box box(String name) {
        long size = u32();
        require(type().equals(name));
        return take(size - HEADER);
    }

    Mp4Box full(String name) {
        var child = box(name);
        child.expect(0);
        return child;
    }

    Mp4Box single(String name) {
        var child = box(name);
        end();
        return child;
    }
}
