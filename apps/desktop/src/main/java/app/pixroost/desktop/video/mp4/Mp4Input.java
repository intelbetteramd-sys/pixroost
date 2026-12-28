package app.pixroost.desktop.video.mp4;

import app.pixroost.sources.folder.data.FolderVideo;

import java.io.IOException;
import java.nio.ByteBuffer;

import static app.pixroost.desktop.video.mp4.Mp4Box.require;
import static app.pixroost.desktop.video.mp4.Mp4Constants.BLOCK;
import static app.pixroost.desktop.video.mp4.Mp4Constants.BRANDS;
import static app.pixroost.desktop.video.mp4.Mp4Constants.HEADER;
import static app.pixroost.desktop.video.mp4.Mp4Constants.MAX_BRANDS_BYTES;
import static app.pixroost.desktop.video.mp4.Mp4Constants.MAX_MOVIE;
import static app.pixroost.desktop.video.mp4.Mp4Constants.MAX_READS;

/** Only ftyp, moov, one mdat and optional empty free padding, in either fast-start or trailer layout. */
final class Mp4Input {
    private final FolderVideo video;
    private final long size;
    private final ByteBuffer block = ByteBuffer.allocate(BLOCK).limit(0);
    private long position;
    private long blockStart;
    private int reads;

    Mp4Input(FolderVideo video) {
        this.video = video;
        size = video.getSize();
    }

    Mp4Profile inspect() throws IOException {
        Mp4Box movie = null;
        long start = 0;
        long end = 0;
        boolean padding = false;
        brands();
        while (position < size) {
            var header = read(HEADER);
            long length = header.u32();
            String type = header.type();
            long payload = length - HEADER;
            if (length == 1) {
                require(type.equals("mdat"));
                long extended = read(Long.BYTES).offset(true);
                require(extended > HEADER + Long.BYTES);
                payload = extended - HEADER - Long.BYTES;
            }
            require(payload >= 0 && payload <= size - position);
            switch (type) {
                case "moov" -> {
                    require(movie == null && payload <= MAX_MOVIE);
                    movie = read((int) payload);
                }
                case "mdat" -> {
                    require(start == 0 && payload > 0);
                    start = position;
                    position += payload;
                    end = position;
                }
                case "free" -> {
                    require(!padding && payload == 0);
                    padding = true;
                }
                default -> throw new UnsupportedOperationException();
            }
        }
        require(movie != null && start != 0);
        var profile = Mp4Profile.parse(movie, start, end);
        video.validate();
        return profile;
    }

    private void brands() throws IOException {
        var header = read(HEADER);
        long length = header.u32() - HEADER;
        require(header.type().equals("ftyp") && length >= 12 && length <= MAX_BRANDS_BYTES);
        var brands = read((int) length);
        require(BRANDS.contains(brands.type()));
        brands.skip(4);
        while (brands.left() > 0) require(BRANDS.contains(brands.type()));
    }

    private Mp4Box read(int length) throws IOException {
        require(length <= size - position);
        byte[] bytes = new byte[length];
        int copied = 0;
        while (copied < length) {
            if (position >= blockStart + block.limit()) {
                require(++reads <= MAX_READS);
                blockStart = position;
                int count = video.read(position, block.clear());
                if (count <= 0 || count != block.position()) throw new IOException("Incomplete video read");
                block.flip();
            }
            int within = (int) (position - blockStart);
            int count = Math.min(length - copied, block.limit() - within);
            block.get(within, bytes, copied, count);
            copied += count;
            position += count;
        }
        return new Mp4Box(bytes);
    }
}
