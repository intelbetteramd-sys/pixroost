package app.pixroost.desktop.video;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** A finite worker transcript; no subprocess or native decoder is involved. */
final class DecoderProcessFake implements DecoderProcess {
    final ByteArrayOutputStream replies = new ByteArrayOutputStream();
    private final InputStream transcript;
    private boolean closed;

    DecoderProcessFake(byte[] transcript) {
        this.transcript = new ByteArrayInputStream(transcript);
    }

    public InputStream output() { return transcript; }
    public InputStream frames() { throw new AssertionError("Control reader accessed frame pipe"); }
    public OutputStream input() { return replies; }
    public boolean isAlive() { return !closed; }
    public void close() { closed = true; }
}
