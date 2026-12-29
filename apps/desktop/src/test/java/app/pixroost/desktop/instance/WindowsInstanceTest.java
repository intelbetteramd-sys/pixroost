package app.pixroost.desktop.instance;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class WindowsInstanceTest {
    @BeforeClass public static void windowsOnly() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"));
    }

    @Test public void quitTargetsOneOwnerAndKeepsItsNameBusyUntilClose() throws Exception {
        var name = uniqueName();
        try (var probe = new Probe(name); var other = WindowsInstance.tryAcquire(uniqueName())) {
            assertNotNull(other);
            probe.expect("ready");
            assertBusy(name);
            assertFalse(WindowsInstance.requestQuit(uniqueName()));
            assertTrue(WindowsInstance.requestQuit(name));
            probe.expectSignal(WindowsInstance.Signal.QUIT);
            assertEquals(WindowsInstance.Signal.NONE, other.awaitSignal(100));
            assertBusy(name);
            probe.expectSignal(WindowsInstance.Signal.QUIT);

            probe.send('c');
            probe.expect("closed");
            assertFreshOwner(name);
            assertTrue(probe.process.isAlive());
        }
    }

    @Test public void secondLaunchShowsOnlyTheMatchingOwnerAndResetsBetweenLaunches() throws Exception {
        var name = uniqueName();
        try (var probe = new Probe(name); var other = WindowsInstance.tryAcquire(uniqueName())) {
            probe.expect("ready");
            assertBusy(name);
            assertBusy(name);
            probe.expectSignal(WindowsInstance.Signal.SHOW);
            probe.expectSignal(WindowsInstance.Signal.NONE);
            assertEquals(WindowsInstance.Signal.NONE, other.awaitSignal(0));
            assertBusy(name);
            probe.expectSignal(WindowsInstance.Signal.SHOW);
            probe.expectSignal(WindowsInstance.Signal.NONE);
            probe.send('w');
            assertTrue(WindowsInstance.requestQuit(name));
            probe.expect("QUIT");
        }
    }

    @Test public void incompatibleShowNameReleasesBothQuitAndMutex() throws Exception {
        var name = uniqueName();
        try (var collision = WindowsInstance.tryAcquire(name + ".Show")) {
            assertNotNull(collision);
            assertThrows(IOException.class, () -> WindowsInstance.tryAcquire(name));
            assertFalse(WindowsInstance.requestQuit(name));
            assertEquals(WindowsInstance.Signal.NONE, collision.awaitSignal(0));
        }
        assertFreshOwner(name);
    }

    @Test public void incompatibleEventNameIsAnErrorAndReleasesTheMutex() throws Exception {
        var name = uniqueName();
        // Win32 shares the namespace between kernel object types.
        try (var collision = WindowsInstance.tryAcquire(name + ".Quit")) {
            assertNotNull(collision);
            assertThrows(IOException.class, () -> WindowsInstance.tryAcquire(name));
            assertFalse(WindowsInstance.requestQuit(name));
            assertEquals(WindowsInstance.Signal.NONE, collision.awaitSignal(0));
        }
        assertFreshOwner(name);
    }

    @Test public void pendingSenderKeepsOldEventOutOfTheNextInstance() throws Exception {
        var name = uniqueName();
        try (var owner = WindowsInstance.tryAcquire(name); var sender = WindowsInstance.openForQuit(name)) {
            assertNotNull(owner);
            assertNotNull(sender);
            assertTrue(WindowsInstance.requestQuit(name));
            assertEquals(WindowsInstance.Signal.QUIT, owner.awaitSignal(0));
            owner.close();
            assertBusy(name);
        }
        assertFreshOwner(name);
    }

    @Test public void abruptExitReleasesOwnership() throws Exception {
        var name = uniqueName();
        try (var probe = new Probe(name)) {
            probe.expect("ready");
            assertBusy(name);
            assertTrue(probe.process.isAlive());
        }
        assertFreshOwner(name);
    }

    private static void assertBusy(String name) throws Exception {
        try (var contender = WindowsInstance.tryAcquire(name)) {
            assertNull(contender);
        }
    }

    private static void assertFreshOwner(String name) throws Exception {
        assertFalse(WindowsInstance.requestQuit(name));
        try (var owner = WindowsInstance.tryAcquire(name)) {
            assertNotNull(owner);
            assertEquals(WindowsInstance.Signal.NONE, owner.awaitSignal(100));
        }
    }

    private static String uniqueName() {
        return "PixroostTest-" + UUID.randomUUID();
    }

    private static final class Probe implements AutoCloseable {
        private final Process process;

        Probe(String name) throws Exception {
            var classpath = classes(WindowsInstanceProbe.class) + File.pathSeparator + classes(WindowsInstance.class);
            process = new ProcessBuilder(
                    Path.of(System.getProperty("java.home"), "bin", "java.exe").toString(),
                    "--enable-native-access=ALL-UNNAMED", "-cp", classpath, WindowsInstanceProbe.class.getName(), name
            ).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        }

        private static Path classes(Class<?> type) throws Exception {
            return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
        }

        void send(int command) throws IOException {
            process.getOutputStream().write(command);
            process.getOutputStream().flush();
        }

        void expectSignal(WindowsInstance.Signal signal) throws Exception {
            send('p');
            expect(signal.name());
        }

        void expect(String state) throws Exception {
            var reply = new FutureTask<>(process.inputReader()::readLine);
            Thread.startVirtualThread(reply);
            assertEquals(state, reply.get(20, TimeUnit.SECONDS));
        }

        @Override public void close() throws InterruptedException {
            process.destroyForcibly();
            assertTrue(process.waitFor(20, TimeUnit.SECONDS));
        }
    }
}
