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
            : Path.of("/usr/lib/pixroost-video-check");
    static final Path IMAGE = WINDOWS ? HOME : HOME.resolve("lib");
    static final Path LAUNCHER = HOME.resolve(WINDOWS ? "Pixroost.exe" : "bin/Pixroost");
    private static final Path RUNTIME = IMAGE.resolve("runtime");
    private static final Path WORKER = IMAGE.resolve("worker/pixroost-decoder.jar");
    private static final Path ENGINE = IMAGE.resolve("engine");

    private InstalledVideo() {}

    static boolean trial() throws Exception {
        return trial(codeSource(), ProcessHandle.current().info().command().map(Path::of).orElseThrow());
    }

    // Profile identity must survive a lost or malformed decoder stamp. Fail before opening a
    // database when the launcher and its application disagree about where they are installed.
    static boolean trial(Path code, Path command) throws IOException {
        boolean installed = LAUNCHER.equals(command);
        if (installed != code.startsWith(HOME)) throw new IOException("Inconsistent installation");
        if (installed) return true;
        if (Files.isDirectory(code)) return false;
        try (var jar = new JarFile(code.toFile())) {
            return jar.getJarEntry(MARKER) != null || jar.getJarEntry("META-INF/pixroost-video-check.mp4") != null;
        }
    }

    private static Path codeSource() throws Exception {
        return Path.of(InstalledVideo.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath();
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
            return Optional.of(checkedInstallation());
        } catch (Exception | LinkageError unavailable) {
            return Optional.empty();
        }
    }

    static DecoderInstallation checkedInstallation() throws Exception {
        var code = codeSource();
        var command = ProcessHandle.current().info().command().map(Path::of).orElseThrow();
        if (!code.getParent().equals(IMAGE.resolve("app")) || !Files.isRegularFile(code, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("application");
        if (!command.equals(LAUNCHER)) throw new IOException("launcher");
        if (!RUNTIME.equals(Path.of(System.getProperty("java.home")).toRealPath())) throw new IOException("runtime");
        var pin = fingerprint(code).orElseThrow(() -> new IOException("stamp"));
        var installation = new DecoderInstallation(RUNTIME, WORKER, ENGINE, pin, true);
        installation.verifyFiles();
        return installation;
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
        if (!safe) throw new IOException(path.startsWith(HOME) ? "package permissions" : "ancestor permissions");
    }
}
