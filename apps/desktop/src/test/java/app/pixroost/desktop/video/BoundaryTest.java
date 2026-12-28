package app.pixroost.desktop.video;

import app.pixroost.desktop.video.win.WindowsDecoder;
import app.pixroost.desktop.video.worker.BoundaryProbe;
import org.junit.Test;
import java.io.*;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.*;
import static org.junit.Assert.*;

public class BoundaryTest {
    @Test public void actualLaunchersDenyFileAndSocketAccess() throws Exception {
        String fixture = System.getProperty("pixroost.videoFixture");
        if (fixture == null) return;
        var root = Path.of(fixture).toRealPath();
        var container = root.resolve("worker");
        boolean windows = System.getProperty("os.name").startsWith("Windows");
        boolean checkTrace = "1".equals(System.getenv("PIXROOST_WORKER_AUDIT")) && !windows;
        if (checkTrace && (!"github-hosted".equals(System.getenv("PIXROOST_RUNNER")) ||
                !"true".equals(System.getenv("GITHUB_ACTIONS")))) throw new IOException("Hosted VM required");
        var probeJar = Files.createTempFile(container, "probe", ".jar");
        Path sentinel = null, trace = null;
        try {
            sentinel = Files.createTempFile(root, "outside", ".txt");
            Files.writeString(sentinel, "private marker");
            if (checkTrace) trace = Files.createTempFile(root, "denial-", ".trace");
            addProbe(container.resolve("pixroost-decoder.jar"), probeJar);
            var jre = root.resolve("jre");
            var libs = root.resolve("engine");
            var options = List.of("-XX:-UsePerfData", "--enable-native-access=ALL-UNNAMED", "-cp",
                    windows ? probeJar.toString() : "/worker.jar", BoundaryProbe.class.getName(),
                    windows ? libs.resolve("libvlc.dll").toString() : "/usr/lib/x86_64-linux-gnu/libvlc.so.5",
                    sentinel.toString());
            try (var process = windows ? WindowsDecoder.launch(new LaunchPlan(jre.resolve("bin/java.exe"), probeJar, libs, options))
                    : checkTrace ? PlaybackAudit.linux(trace, jre, probeJar, libs, options)
                                 : LinuxDecoder.launch(jre, probeJar, libs, options)) {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
                while (process.isAlive() && System.nanoTime() < deadline) Thread.sleep(10);
                assertFalse(process.isAlive());
                int result = process.output().read();
                if (result != 42) {
                    var error = new String(process.frames().readNBytes(2048), java.nio.charset.StandardCharsets.UTF_8);
                    for (String token : List.of("bwrap:", "Permission denied", "java.lang.", "NoSuchFileException",
                            "NoSuchElementException", "IllegalStateException", "IllegalArgumentException", "library",
                            "AccessDeniedException", "NoClassDefFoundError", "UnsatisfiedLinkError", "GLIBC_")) {
                        if (error.contains(token)) System.out.println("Worker diagnostic " + token);
                    }
                }
                assertEquals(42, result);
                assertEquals(-1, process.output().read());
                if (checkTrace) {
                    try (var lines = Files.lines(trace)) {
                        assertTrue(lines.dropWhile(line -> !line.contains("execve(\"/runtime/bin/java\""))
                                .anyMatch(line -> line.contains("socket(AF_INET,") && line.contains("EPERM")));
                    }
                }
                System.out.println("Sandbox denied outside read, library write and IPv4 socket");
            }
        } finally {
            if (trace != null) Files.deleteIfExists(trace);
            Files.deleteIfExists(probeJar);
            if (sentinel != null) Files.deleteIfExists(sentinel);
        }
    }

    private static void addProbe(Path worker, Path destination) throws IOException {
        try (var in = new JarInputStream(Files.newInputStream(worker));
             var out = new JarOutputStream(Files.newOutputStream(destination))) {
            for (var entry = in.getNextJarEntry(); entry != null; entry = in.getNextJarEntry()) {
                out.putNextEntry(new JarEntry(entry.getName()));
                in.transferTo(out);
                out.closeEntry();
            }
            String name = BoundaryProbe.class.getName().replace('.', '/') + ".class";
            out.putNextEntry(new JarEntry(name));
            try (var data = BoundaryProbe.class.getClassLoader().getResourceAsStream(name)) {
                assertNotNull(data);
                data.transferTo(out);
            }
            out.closeEntry();
        }
    }
}
