package app.pixroost.desktop.video;

import app.pixroost.sources.folder.data.FolderVideo;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.function.LongConsumer;
import static app.pixroost.desktop.video.worker.VideoWire.*;

/** Host side of the control and PCM pipe. Frame delivery is always handled on a separate pipe. */
final class DecoderChannel {
    @FunctionalInterface interface Samples { void enqueue(byte[] samples, long deadline) throws IOException; }

    private final DataInputStream in;
    private final DataOutputStream out;
    private final FolderVideo source;
    private final ByteBuffer bytes = ByteBuffer.allocate(MAX_READ);

    DecoderChannel(FolderVideo source, DecoderProcess process) {
        this.source = source;
        in = new DataInputStream(new BufferedInputStream(process.output()));
        out = new DataOutputStream(process.input());
    }

    void receive(LongConsumer progress, Samples sink) throws IOException {
        for (int i = 0; i < CLOCK_ROUNDS; i++) {
            if (in.readUnsignedByte() != CLOCK) throw new IOException("Calibration missing");
            out.writeLong(System.nanoTime());
            out.flush();
        }
        if (in.readUnsignedByte() != READY) throw new IOException("Calibration incomplete");
        long roundTrip = in.readLong();
        if (roundTrip < 0 || roundTrip > RTT_LIMIT_NS) throw new IOException("Clock uncertainty");
        for (;;) {
            switch (in.readUnsignedByte()) {
                case READ -> read();
                case AUDIO -> audio(sink);
                case TIME -> progress.accept(in.readLong());
                case END -> { return; }
                default -> throw new IOException("Invalid decoder message");
            }
        }
    }

    private void read() throws IOException {
        long offset = in.readLong();
        int n = in.readInt();
        if (offset < 0 || offset > source.getSize() || n < 1 || n > MAX_READ)
            throw new IOException("Invalid video range");
        int count = source.read(offset, bytes.clear().limit(n));
        if (count == -1 && offset == source.getSize()) count = 0;
        if (count != bytes.position() || count < 0 || count > n || (count == 0 && offset != source.getSize()))
            throw new IOException("Incomplete video read");
        out.writeInt(count);
        out.write(bytes.array(), 0, count);
        out.flush();
    }

    private void audio(Samples sink) throws IOException {
        int count = in.readInt();
        long deadline = in.readLong();
        long lead = deadline - System.nanoTime();
        if (count <= 0 || count > MAX_SAMPLES || lead < -2_000_000_000L || lead > 2_000_000_000L)
            throw new IOException("Invalid PCM packet");
        byte[] samples = new byte[count * SAMPLE_BYTES];
        in.readFully(samples);
        sink.enqueue(samples, deadline);
    }
}
