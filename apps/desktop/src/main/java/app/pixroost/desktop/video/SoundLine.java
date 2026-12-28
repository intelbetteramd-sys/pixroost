package app.pixroost.desktop.video;

import javax.sound.sampled.*;
import static app.pixroost.desktop.video.worker.VideoWire.*;

final class SoundLine implements AudioDevice {
    private static final int PRIMING_FRAMES = RATE * 110 / 1000;
    private final SourceDataLine output;

    SoundLine() throws LineUnavailableException {
        var format = new AudioFormat(RATE, 16, 2, true, false);
        output = AudioSystem.getSourceDataLine(format);
        output.open(format, RATE / 5 * SAMPLE_BYTES);
    }

    public void prepare() {
        // Cold start can exceed half a second. Drain the silent prefix before starting the decoder clock.
        write(new byte[PRIMING_FRAMES * SAMPLE_BYTES], 0, PRIMING_FRAMES);
        output.start();
        output.drain();
    }

    public int availableFrames() { return output.available() / SAMPLE_BYTES; }
    public long position() { return Math.max(0L, output.getLongFramePosition() - PRIMING_FRAMES); }
    public int capacity() { return output.getBufferSize() / SAMPLE_BYTES; }
    public boolean open() { return output.isOpen(); }
    public void start() { output.start(); }
    public void write(byte[] pcm, int offset, int count) {
        if (output.write(pcm, offset * SAMPLE_BYTES, count * SAMPLE_BYTES) != count * SAMPLE_BYTES)
            throw new IllegalStateException("Partial audio write");
    }
    public void close() {
        try {
            output.stop();
            output.flush();
        } finally { output.close(); }
    }
}
