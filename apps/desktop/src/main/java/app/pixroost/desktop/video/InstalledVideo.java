package app.pixroost.desktop.video;

import app.pixroost.desktop.video.win.WindowsInstallGuard;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Optional;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/** The private hardware trial is confined to a distinct, administrator-installed application. */
final class InstalledVideo {
    static final String MARKER = "META-INF/pixroost-video-check.sha256";
    static final boolean WINDOWS = java.io.File.separatorChar == '\\';
    static final Path HOME = WINDOWS ? Path.of("C:\\Program Files\\Pixroost Video Check")
            : Path.of("/opt/pixroost-video-check");
    static final Path IMAGE = WINDOWS ? HOME : HOME.resolve("lib");
    static final Path LAUNCHER = HOME.resolve(WINDOWS ? "Pixroost.exe" : "bin/Pixroost");
    private static final Path RUNTIME = IMAGE.resolve("runtime");
    private static final Path WORKER = IMAGE.resolve("worker/pixroost-decoder.jar");
    private static final Path ENGINE = IMAGE.resolve("engine");

    private InstalledVideo() {}

    static boolean trial() {
        try {
            var code = codeSource();
            return Files.isRegularFile(code) && fingerprint(code).isPresent();
        } catch (Exception unavailable) {
            return false;
        }
    }

    private static Path codeSource() throws Exception {
        return Path.of(InstalledVideo.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    // Open our own JAR explicitly. A classpath resource, environment or sidecar cannot grant permission.
    static Optional<String> fingerprint(Path jar) throws IOException {
        try (var file = new JarFile(jar.toFile())) {
            var entry = file.getJarEntry(MARKER);
            if (entry == null || entry.getSize() != 64) return Optional.empty();
            try (var data = file.getInputStream(entry)) {
                String value = new String(data.readNBytes(65), StandardCharsets.US_ASCII);
                return Optional.of(value).filter(s -> s.matches("[a-f0-9]{64}"));
            }
        }
    }

    static Optional<DecoderInstallation> locate() {
        try {
            var code = codeSource();
            var process = ProcessHandle.current().info().command();
            if (!code.getParent().equals(IMAGE.resolve("app")) ||
                    !process.map(Path::of).filter(LAUNCHER::equals).isPresent() ||
                    !RUNTIME.equals(Path.of(System.getProperty("java.home"))) ||
                    !Files.isRegularFile(code, LinkOption.NOFOLLOW_LINKS)) return Optional.empty();
            var pin = fingerprint(code);
            if (pin.isEmpty()) return Optional.empty();
            var installation = new DecoderInstallation(RUNTIME, WORKER, ENGINE, pin.get(), true);
            installation.verifyFiles();
            return Optional.of(installation);
        } catch (Exception | LinkageError unavailable) {
            return Optional.empty();
        }
    }

    static void checkPermissions() throws IOException {
        requireProtected(HOME.getParent());
        if (!WINDOWS) {
            requireProtected(HOME.getRoot());
            requireProtected(Path.of("/usr"));
            requireProtected(Path.of("/usr/bin"));
            requireProtected(Path.of("/usr/bin/bwrap"));
            if (!Files.isExecutable(Path.of("/usr/bin/bwrap"))) throw new IOException("Sandbox unavailable");
        }
        try (Stream<Path> files = Files.walk(HOME)) {
            var it = files.iterator();
            while (it.hasNext()) {
                var path = it.next();
                if (!WINDOWS && Files.isSymbolicLink(path)) {
                    // Inventory verifies the link text. The target must still live in its own protected tree.
                    var tree = path.startsWith(ENGINE) ? ENGINE : RUNTIME;
                    if (!path.startsWith(tree) || !path.toRealPath().startsWith(tree))
                        throw new IOException("Unexpected installation link");
                } else {
                    requireProtected(path);
                }
            }
        }
    }

    static void requireProtected(Path path) throws IOException {
        boolean safe = WINDOWS ? WindowsInstallGuard.protectedEntry(path) :
                !Files.isSymbolicLink(path) &&
                (int)Files.getAttribute(path, "unix:uid", LinkOption.NOFOLLOW_LINKS) == 0 &&
                ((int)Files.getAttribute(path, "unix:mode", LinkOption.NOFOLLOW_LINKS) & 0022) == 0;
        if (!safe) throw new IOException("Unprotected decoder installation");
    }
}
