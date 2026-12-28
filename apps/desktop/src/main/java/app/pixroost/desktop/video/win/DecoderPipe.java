package app.pixroost.desktop.video.win;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Objects;

import static app.pixroost.desktop.video.win.Win32Constants.*;
import static java.lang.foreign.MemorySegment.NULL;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/** The child endpoint lives only during startup. Each parent endpoint serializes its own I/O and close. */
final class DecoderPipe implements AutoCloseable {
    private MemorySegment child = NULL;
    private MemorySegment parent = NULL;
    private final Arena storage = Arena.ofShared();
    private final MemorySegment buffer = storage.allocate(TRANSFER_SIZE);
    private final MemorySegment transferred = storage.allocate(JAVA_INT);
    private final MemorySegment state = Win32.state(storage);
    private volatile boolean closing;

    MemorySegment open(Arena arena, boolean childReads) throws IOException {
        var reader = arena.allocate(ADDRESS);
        var writer = arena.allocate(ADDRESS);
        Win32.PIPE.check(state, reader, writer, NULL, 0);
        child = (childReads ? reader : writer).get(ADDRESS, 0);
        parent = (childReads ? writer : reader).get(ADDRESS, 0);
        Win32.INHERIT.check(state, child, HANDLE_FLAG_INHERIT, HANDLE_FLAG_INHERIT);
        return child;
    }

    void releaseChild() {
        Win32.close(child);
        child = NULL;
    }

    InputStream source() {
        return new InputStream() {
            @Override
            public int read() throws IOException {
                byte[] one = new byte[1];
                return read(one) < 0 ? -1 : Byte.toUnsignedInt(one[0]);
            }

            @Override
            public int read(byte[] bytes, int offset, int length) throws IOException {
                Objects.checkFromIndexSize(offset, length, bytes.length);
                return length == 0 ? 0 : receive(bytes, offset, Math.min(length, TRANSFER_SIZE));
            }

            @Override
            public void close() {
                DecoderPipe.this.close();
            }
        };
    }

    OutputStream sink() {
        // Unbuffered. FlushFileBuffers would wait for the worker to consume input, even while paused.
        return new OutputStream() {
            @Override
            public void write(int value) throws IOException {
                write(new byte[] { (byte) value });
            }

            @Override
            public void write(byte[] bytes, int offset, int length) throws IOException {
                Objects.checkFromIndexSize(offset, length, bytes.length);
                send(bytes, offset, length);
            }

            @Override
            public void close() {
                DecoderPipe.this.close();
            }
        };
    }

    private synchronized int receive(byte[] bytes, int offset, int length) throws IOException {
        int count;
        do {
            ensureOpen();
            if ((int) Win32.READ.call(state, parent, buffer, length, transferred, NULL) == 0) {
                if (Win32.error(state) == ERROR_BROKEN_PIPE) return -1;
                throw Win32.READ.failure(state);
            }
            count = transferred.get(JAVA_INT, 0);
        } while (count == 0);
        MemorySegment.copy(buffer, 0, MemorySegment.ofArray(bytes), offset, count);
        return count;
    }

    private synchronized void send(byte[] bytes, int offset, int length) throws IOException {
        while (length > 0) {
            ensureOpen();
            int chunk = Math.min(length, TRANSFER_SIZE);
            MemorySegment.copy(MemorySegment.ofArray(bytes), offset, buffer, 0, chunk);
            Win32.WRITE.check(state, parent, buffer, chunk, transferred, NULL);
            int count = transferred.get(JAVA_INT, 0);
            if (count == 0) throw new IOException("No progress writing decoder input");
            offset += count;
            length -= count;
        }
    }

    private void ensureOpen() throws IOException {
        if (closing) throw new IOException("Decoder pipe closed");
    }

    @Override
    public void close() {
        closing = true;
        synchronized (this) {
            if (!storage.scope().isAlive()) return;
            Win32.close(parent);
            storage.close();
        }
    }
}
