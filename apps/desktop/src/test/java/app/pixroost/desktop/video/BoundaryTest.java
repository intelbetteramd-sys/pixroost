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
        var probeJar = Files.createTempFile(container, "probe", ".jar");
        var sentinel = Files.createTempFile(root, "outside", ".txt");
        Files.writeString(sentinel, "private marker");
        try {
            addProbe(container.resolve("pixroost-decoder.jar"), probeJar);
            var jre = root.resolve("jre");
            var libs = root.resolve("engine");
            var windows = System.getProperty("os.name").startsWith("Windows");
            var options = List.of("-XX:-UsePerfData", "--enable-native-access=ALL-UNNAMED", "-cp",
                    windows ? probeJar.toString() : "/worker.jar", BoundaryProbe.class.getName(),
                    windows ? libs.resolve("libvlc.dll").toString() : "/usr/lib/x86_64-linux-gnu/libvlc.so.5",
                    sentinel.toString());
            try (var process = windows ? WindowsDecoder.launch(new LaunchPlan(jre.resolve("bin/java.exe"), probeJar, libs, options))
                    : LinuxDecoder.launch(jre, probeJar, libs, options)) {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
                while (process.isAlive() && System.nanoTime() < deadline) Thread.sleep(10);
                assertFalse(process.isAlive());
                assertEquals(42, process.output().read());
                assertEquals(-1, process.output().read());
                System.out.println("Sandbox denied outside read, library write and IPv4 socket");
            }
        } finally {
            Files.deleteIfExists(probeJar);
            Files.deleteIfExists(sentinel);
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
