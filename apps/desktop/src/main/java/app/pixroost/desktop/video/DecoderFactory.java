package app.pixroost.desktop.video;

import app.pixroost.desktop.video.mp4.Mp4Profile;
import java.io.IOException;

@FunctionalInterface
interface DecoderFactory {
    DecoderProcess open(Mp4Profile profile, long size, long offsetMs) throws IOException;
}
