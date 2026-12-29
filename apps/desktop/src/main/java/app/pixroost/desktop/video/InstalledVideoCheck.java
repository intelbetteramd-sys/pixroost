package app.pixroost.desktop.video;

import app.pixroost.sources.folder.data.FolderVideo;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;
import java.nio.file.Path;

/** An installed-launcher check. No command-line paths or library access. */
public final class InstalledVideoCheck {
    private InstalledVideoCheck() {}

    public static int run() {
        try {
            InstalledVideo.checkedInstallation();
        } catch (Exception | LinkageError unavailable) {
            String category = switch (String.valueOf(unavailable.getMessage())) {
                case "application", "launcher", "runtime", "stamp", "package permissions", "ancestor permissions",
                     "Unexpected installation link", "No trusted sandbox", "Sandbox unavailable",
                     "Unverified installation", "Untrusted path", "External library link" -> unavailable.getMessage();
                default -> unavailable.getClass().getSimpleName();
            };
            System.err.println("Video installation rejected: " + category);
            return 3;
        }
        try (var source = new Sample(); var session = DesktopVideo.open(source)) {
            session.seek(5_000);
            if (!preview(session, false)) return 4;
            session.seek(6_000);
            return preview(session, true) ? 0 : 5;
        } catch (Exception | LinkageError failure) {
            return 6;
        }
    }

    private static boolean preview(DesktopVideo session, boolean white) throws InterruptedException {
        session.preview();
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(25);
        while (session.snapshot().state() == DesktopVideo.State.STARTING && System.nanoTime() < until)
            Thread.sleep(25);
        var frame = session.frame();
        if (session.snapshot().state() != DesktopVideo.State.PAUSED || frame == null) return false;
        int value = Byte.toUnsignedInt(frame.bgra()[0]);
        return white ? value > 200 : value < 32;
    }

    private static final class Sample implements FolderVideo {
        private final byte[] bytes;

        Sample() throws Exception {
            var path = Path.of(InstalledVideo.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            try (var jar = new JarFile(path.toFile());
                 var in = jar.getInputStream(jar.getJarEntry("META-INF/pixroost-video-check.mp4"))) {
                bytes = in.readNBytes(65537);
                if (bytes.length > 65536) throw new IOException("Unexpected sample");
            }
        }

        public long getSize() { return bytes.length; }
        public void validate() {}
        public int read(long offset, ByteBuffer out) {
            if (offset >= bytes.length) return -1;
            int n = Math.min(out.remaining(), bytes.length - (int)offset);
            out.put(bytes, (int)offset, n);
            return n;
        }
        public void close() {}
    }
}
