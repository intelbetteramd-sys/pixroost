import java.util.List;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Split a marker between packets and wait for its onset before supplying the ID. */
public final class AudioSinkTest {
    private static byte[] packet(int start) {
        var samples = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
        samples.position(start * 4);
        while (samples.hasRemaining()) samples.putShort((short)8192).putShort((short)4915);
        return samples.array();
    }

    public static void main(String[] args) throws Exception {
        try (AudioSink sink = new AudioSink(false)) {
            sink.enqueue(packet(896), System.nanoTime());
            long start = System.nanoTime();
            while (sink.hits().isEmpty()) {
                if (System.nanoTime() - start > 2_000_000_000L) throw new AssertionError("Missing onset");
                Thread.sleep(1);
            }
            var first = sink.hits().getFirst();
            if (!sink.ids().equals(List.of(-1))) throw new AssertionError("Premature marker ID");
            sink.enqueue(packet(0), System.nanoTime());
            if (!sink.ids().equals(List.of(2)) || first.time() != sink.hits().getFirst().time())
                throw new AssertionError("Split marker was lost or retimed");
            sink.flush();
            sink.enqueue(packet(0), System.nanoTime() + 1_000_000_000L);
            sink.flush();
            if (!sink.ids().equals(List.of(2))) throw new AssertionError("Unplayed marker leaked");
        }
    }
}
