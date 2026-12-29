package app.pixroost.desktop.video;

import java.io.IOException;
import java.nio.file.*;
import java.util.jar.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class InstalledVideoTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    @Test public void ordinaryClasspathAndLooseFileCannotActivateTrial() throws Exception {
        var loose = temp.newFolder().toPath();
        Files.writeString(loose.resolve("pixroost-video-check.sha256"), "a".repeat(64));
        assertFalse(InstalledVideo.trial());
        assertFalse(DesktopVideo.available());
        assertEquals(3, InstalledVideoCheck.run());
    }

    @Test public void trialCannotFallBackToTheLibraryProfileWhenItsStampIsLost() throws IOException {
        var installed = InstalledVideo.IMAGE.resolve("app/missing.jar");
        assertTrue(InstalledVideo.trial(installed, InstalledVideo.LAUNCHER));
        var unrelated = Path.of("other");
        assertThrows(IOException.class, () -> InstalledVideo.trial(installed, unrelated));
        assertThrows(IOException.class, () -> InstalledVideo.trial(jar(null), InstalledVideo.LAUNCHER));
        assertTrue(InstalledVideo.trial(jar("malformed"), unrelated));
        assertFalse(InstalledVideo.trial(jar(null), unrelated));
        var broken = temp.newFile().toPath();
        assertThrows(IOException.class, () -> InstalledVideo.trial(broken, unrelated));
    }

    @Test public void stampIsReadFromTheSpecifiedJarOnly() throws IOException {
        assertTrue(InstalledVideo.fingerprint(jar(null)).isEmpty());
        assertTrue(InstalledVideo.fingerprint(jar("a".repeat(63))).isEmpty());
        assertTrue(InstalledVideo.fingerprint(jar("a".repeat(64) + "\n")).isEmpty());
        assertTrue(InstalledVideo.fingerprint(jar("X".repeat(64))).isEmpty());
        assertEquals("a".repeat(64), InstalledVideo.fingerprint(jar("a".repeat(64))).orElseThrow());
    }

    @Test public void inventoryCoversTheWorkerRuntimeAndExtraPlugins() throws IOException {
        var engine = temp.newFolder().toPath();
        var runtime = temp.newFolder().toPath();
        var worker = temp.newFile().toPath();
        var lib = Files.writeString(engine.resolve("module"), "lib");
        var vm = Files.writeString(runtime.resolve("vm"), "vm");
        var pin = RuntimeInventory.digest(engine, worker, runtime);
        assertTrue(RuntimeInventory.matches(engine, worker, runtime, pin));
        Files.writeString(worker, "new");
        assertFalse(RuntimeInventory.matches(engine, worker, runtime, pin));
        Files.writeString(worker, "");
        Files.writeString(vm, "VM");
        assertFalse(RuntimeInventory.matches(engine, worker, runtime, pin));
        Files.writeString(vm, "vm");
        Files.writeString(lib, "Lib");
        assertFalse(RuntimeInventory.matches(engine, worker, runtime, pin));
        Files.writeString(lib, "lib");
        Files.createFile(engine.resolve("extra"));
        assertFalse(RuntimeInventory.matches(engine, worker, runtime, pin));
    }

    private Path jar(String pin) throws IOException {
        var file = temp.newFile().toPath();
        try (var out = new JarOutputStream(Files.newOutputStream(file))) {
            if (pin != null) {
                out.putNextEntry(new JarEntry(InstalledVideo.MARKER));
                out.write(pin.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                out.closeEntry();
            }
        }
        return file;
    }
}
