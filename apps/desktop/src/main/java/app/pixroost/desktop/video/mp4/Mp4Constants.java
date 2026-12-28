package app.pixroost.desktop.video.mp4;

import java.util.Set;

final class Mp4Constants {
    static final Set<String> BRANDS = Set.of("isom", "iso2", "avc1", "mp41", "mp42");
    static final int BASELINE = 66;
    static final int MAIN = 77;
    static final int HIGH = 100;
    static final int AAC_FRAME = 1024;
    static final int MAX_CODED_HEIGHT = 1088;
    static final int BLOCK = 1 << 20;
    static final int MAX_MOVIE = 4 * BLOCK;
    static final int MAX_READS = 8192;
    static final int MAX_BRANDS_BYTES = 64;
    static final int MAX_SAMPLES = 500_000;
    static final int MAX_SAMPLE_BYTES = 8 * BLOCK;
    static final int MAX_WIDTH = 1920;
    static final int MAX_HEIGHT = 1080;
    static final int MAX_FPS = 30;
    static final int MAX_PARAMETER_BYTES = 1024;
    static final int MILLIS = 1000;
    static final int UNITY = 1 << 16;
    static final int HEADER = 8;

    private Mp4Constants() {}
}
