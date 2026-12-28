package app.pixroost.desktop.video;

import javax.sound.sampled.*;
import static app.pixroost.desktop.video.worker.VideoWire.*;

final class SoundLine implements AudioDevice {
    private final SourceDataLine output;

    SoundLine() throws LineUnavailableException {
        var format = new AudioFormat(RATE, 16, 2, true, false);
        output = AudioSystem.getSourceDataLine(format);
        output.open(format, RATE / 5 * SAMPLE_BYTES);
    }

    public int availableFrames() { return output.available() / SAMPLE_BYTES; }
    public long position() { return output.getLongFramePosition(); }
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
