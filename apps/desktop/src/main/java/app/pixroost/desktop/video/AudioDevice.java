package app.pixroost.desktop.video;

import javax.sound.sampled.*;

/** JVM-side endpoint. No microphone, mixer or sound-server connection in the worker. */
interface AudioDevice extends AutoCloseable {
    default void prepare() {}
    int availableFrames();
    long position();
    int capacity();
    boolean open();
    void start();
    void write(byte[] pcm, int offset, int count);
    @Override void close();

    @FunctionalInterface interface Factory {
        AudioDevice create() throws LineUnavailableException;
    }
}
