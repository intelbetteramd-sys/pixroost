package app.pixroost.desktop.video;

import app.pixroost.sources.folder.data.FolderVideo;
import java.nio.ByteBuffer;

/** Configurable short reads and broken source responses, without user files. */
final class FolderVideoFake implements FolderVideo {
    final byte[] bytes = {11, 22, 33, 44};
    int reads;
    int readLimit = Integer.MAX_VALUE;
    Integer result;

    public long getSize() { return bytes.length; }

    public int read(long offset, ByteBuffer destination) {
        reads++;
        if (result != null) return result;
        if (offset == bytes.length) return -1;
        int count = Math.min(readLimit, Math.min(destination.remaining(), bytes.length - (int) offset));
        destination.put(bytes, (int) offset, count);
        return count;
    }

    public void validate() {}
    public void close() { throw new AssertionError("Channel closed borrowed source"); }
}
