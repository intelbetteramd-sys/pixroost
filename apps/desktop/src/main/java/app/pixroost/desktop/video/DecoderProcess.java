package app.pixroost.desktop.video;

import java.io.InputStream;
import java.io.OutputStream;

/** Owns the whole isolation boundary. Closing must abort all three pipes, including stalled operations. */
public interface DecoderProcess extends AutoCloseable {
    InputStream output();
    InputStream frames();
    OutputStream input();
    boolean isAlive();
    default long processId() { throw new UnsupportedOperationException(); }
    @Override void close();
}
