package app.pixroost.desktop.startup

import app.pixroost.desktop.library.DesktopLibrarySourcesFixture
import app.pixroost.desktop.startup.DesktopStartup.Result
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class DesktopStartupTest {
    private val fixture = DesktopLibrarySourcesFixture()
    private val profile = fixture.privateDirectory
    private val exe = fixture.root.resolve("Фотографии и видео/Pixroost.exe")
    private val entry = FakeEntry()

    private fun service(path: Path? = exe) = DesktopStartup(profile, path, entry)

    @AfterTest
    fun close() = fixture.close()

    @Test
    fun `the first confirmed choice registers one quoted Unicode path only once`() = runBlocking {
        assertEquals(Result.Enabled, service().finishFirstRun(true))
        assertEquals("\"$exe\" --startup", entry.command)
        assertTrue(service().startInTray(arrayOf("--startup")))
        assertFalse(service().startInTray(arrayOf("--startup", "extra")))
        assertFalse(service().startInTray(emptyArray()))
        assertEquals(Result.AlreadyHandled, service().finishFirstRun(true))
        assertEquals(1, entry.writes)
    }

    @Test
    fun `declining survives a new process`() = runBlocking {
        assertFalse(service().startInTray(arrayOf("--startup")))
        assertEquals(Result.Disabled, service().finishFirstRun(false))
        assertEquals(Result.AlreadyHandled, service().finishFirstRun(true))
        assertEquals(0, entry.writes)
        assertNull(entry.command)
    }

    @Test
    fun `no repeated setup can undo a Windows opt out`() = runBlocking {
        service().finishFirstRun(true)
        entry.command = null
        assertEquals(Result.AlreadyHandled, service().finishFirstRun(true))
        assertNull(entry.command)
        assertFalse(service().startInTray(arrayOf("--startup")))
    }

    @Test
    fun `disable removes only our own exact command`() = runBlocking {
        service().finishFirstRun(true)
        assertEquals(Result.Disabled, service().disable())
        assertNull(entry.command)
        entry.command = "another installation"
        assertEquals(Result.Conflict, service().disable())
        assertEquals("another installation", entry.command)
    }

    @Test
    fun `access denied is reported without registering a login command`() = runBlocking {
        entry.denied = true
        assertEquals(Result.Failed, service().finishFirstRun(true))
        assertFalse(service().startInTray(arrayOf("--startup")))
        assertNull(entry.command)
    }

    @Test
    fun `unsupported builds never touch Windows settings`() = runBlocking {
        val unsupported = DesktopStartup(
            profile,
            null,
            object : StartupEntry {
                override var command: String?
                    get() = fail("Read")
                    set(value) = fail("Write")
            },
        )
        assertEquals(Result.Unavailable, unsupported.finishFirstRun(true))
        assertEquals(Result.Unavailable, unsupported.disable())
        assertFalse(unsupported.startInTray(arrayOf("--startup")))
    }

    @Test
    fun `first run cannot overwrite a conflicting value`() = runBlocking {
        entry.command = "other"
        assertEquals(Result.Conflict, service().finishFirstRun(true))
        assertEquals("other", entry.command)
    }

    @Test
    fun `MSIX and development launchers never claim a first-run decision`() = runBlocking {
        assertFalse(StartupInstallation.current(profile).available)
        val packaged = DesktopStartup(profile, exe, entry, packaged = true)
        assertFalse(packaged.available)
        assertEquals(Result.Unavailable, packaged.finishFirstRun(true))
        assertEquals(Result.Enabled, service().finishFirstRun(true))
    }

    @Test
    fun `only the installed application with its own code may offer login startup`() {
        val root = fixture.root
        val bin = root.resolve("Pixroost/Pixroost.exe")
        val jar = root.resolve("Pixroost/app/desktop.jar")
        assertTrue(StartupInstallation.matches(root, bin, jar))
        assertFalse(StartupInstallation.matches(root, bin, root.resolve("classes")))
        assertFalse(StartupInstallation.matches(root, root.resolve("Pixroost Video Check/Pixroost.exe"), jar))
        assertFalse(StartupInstallation.matches(root, root.resolve("java.exe"), jar))
    }

    @Test
    fun `a copied distribution in a temporary directory does not qualify as installed`() {
        if (java.io.File.separatorChar != '\\') return
        val machineRoot = WindowsLogin.programFiles()
        val copy = fixture.root.resolve("Pixroost")
        assertFalse(
            StartupInstallation.matches(machineRoot, copy.resolve("Pixroost.exe"), copy.resolve("app/desktop.jar")),
        )
    }

    @Test
    fun `invalid paths and oversized commands are unavailable`() {
        assertFalse(service(Path.of("Pixroost.exe")).available)
        assertFalse(service(fixture.root.resolve("x".repeat(260))).available)
    }

    @Test
    fun `all later setup choices preserve an external opt out`() = runBlocking {
        service().finishFirstRun(true)
        entry.command = null
        val before = entry.writes
        for (sequence in 0..15) {
            repeat(4) { bit ->
                assertEquals(Result.AlreadyHandled, service().finishFirstRun(sequence and (1 shl bit) != 0))
            }
        }
        assertEquals(before, entry.writes)
        assertNull(entry.command)
    }

    private class FakeEntry : StartupEntry {
        var writes = 0
        var denied = false
        override var command: String? = null
            set(value) {
                if (denied) throw IOException()
                writes++
                field = value
            }
    }
}
