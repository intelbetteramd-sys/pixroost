package app.pixroost.desktop.library

import app.pixroost.database.DesktopProfileDriver
import app.pixroost.desktop.DesktopConstants
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.ResourceBundle
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class DesktopProfileLockTest {
    @Test
    fun `second owner cannot open the database and closing permits a fresh runtime`() {
        DesktopLibrarySourcesFixture().use { fixture ->
            val directory = fixture.privateDirectory
            assertNotNull(DesktopLibraryRuntime.open(directory)).use {
                assertNull(DesktopLibraryRuntime.open(directory.resolve(".")) { fail("Database opened twice") })
                assertNotNull(DesktopProfileLock.tryAcquire(fixture.root)).close()
                probe(directory, "busy")
            }
            assertNotNull(DesktopLibraryRuntime.open(directory)).close()
        }
    }

    @Test
    fun `lock is held before driver creation and released on failure`() {
        DesktopLibrarySourcesFixture().use { fixture ->
            val directory = fixture.privateDirectory
            assertFailsWith<IllegalStateException> {
                DesktopLibraryRuntime.open(directory) { path ->
                    assertNull(DesktopProfileLock.tryAcquire(path))
                    error("Driver creation failed")
                }
            }
            assertNotNull(DesktopLibraryRuntime.open(directory)).close()
        }
    }

    @Test
    fun `lock file IO error is not contention and does not poison retry`() {
        DesktopLibrarySourcesFixture().use { fixture ->
            val directory = fixture.privateDirectory
            val path = Files.createDirectory(directory.resolve(DesktopConstants.PROFILE_LOCK_FILE))
            assertFailsWith<IOException> { DesktopLibraryRuntime.open(directory) { fail("Database opened") } }
            Files.delete(path)
            assertNotNull(DesktopProfileLock.tryAcquire(directory)).close()
        }
    }

    @Test
    fun `a killed process leaves no stale lock and the next process owns the profile`() {
        DesktopLibrarySourcesFixture().use { fixture ->
            val directory = fixture.privateDirectory
            repeat(2) {
                probe(directory, "acquired") {
                    assertNull(
                        DesktopLibraryRuntime.open(directory) {
                            fail("Database opened in another process")
                        },
                    )
                }
            }
            assertNotNull(DesktopLibraryRuntime.open(directory)).close()
        }
    }

    @Test
    fun `busy message is localized separately from storage errors`() {
        val english = ResourceBundle.getBundle("library", Locale.ROOT)
        val russian = ResourceBundle.getBundle("library", Locale.forLanguageTag("ru"))
        assertNotEquals(english.getString("profile_in_use"), russian.getString("profile_in_use"))
        for (bundle in listOf(english, russian)) {
            assertNotEquals(bundle.getString("storage_error"), bundle.getString("profile_in_use"))
        }
    }

    @Test
    fun `connections outside the pool close before unlock even if database initialization fails`() {
        DesktopLibrarySourcesFixture().use { fixture ->
            val directory = fixture.privateDirectory
            val tracker = TrackingProfileDriver { assertNull(DesktopProfileLock.tryAcquire(directory)) }
            val driver = DesktopProfileDriver(tracker)
            assertFailsWith<IllegalStateException> {
                DesktopLibraryRuntime.open(directory) {
                    // Simulate cancellation between opening a handle and transferring it to Room.
                    driver.open(":memory:")
                    driver.open(":memory:").close()
                    assertEquals(1, tracker.openCount)
                    tracker.rejectOpen = true
                    driver
                }
            }
            assertEquals(0, tracker.openCount)
            tracker.rejectOpen = false
            assertFailsWith<IllegalStateException> { driver.open(":memory:") }
            assertNotNull(DesktopProfileLock.tryAcquire(directory)).close()
        }
    }

    @Test
    fun `immediate shutdown drains Room work before releasing each new profile`() {
        repeat(30) {
            DesktopLibrarySourcesFixture().use { fixture ->
                val tracker = TrackingProfileDriver()
                val runtime = assertNotNull(
                    DesktopLibraryRuntime.open(fixture.privateDirectory) {
                        DesktopProfileDriver(tracker)
                    },
                )
                assertTrue(tracker.openCount > 0)
                runtime.close()
                assertEquals(0, tracker.openCount)
                assertNotNull(DesktopProfileLock.tryAcquire(fixture.privateDirectory)).close()
            }
        }
    }

    private fun probe(directory: Path, expected: String, whileRunning: () -> Unit = {}) {
        // Gradle's test worker class path may only contain the bootstrap jar.
        val classes = listOf(DesktopProfileProbe::class.java, DesktopProfileLock::class.java, Unit::class.java)
        val classpath = classes.joinToString(File.pathSeparator) {
            File(it.protectionDomain.codeSource.location.toURI()).path
        }
        val process = ProcessBuilder(
            Path.of(System.getProperty("java.home"), "bin", "java").toString(),
            "-cp",
            classpath,
            DesktopProfileProbe::class.java.name,
            directory.toString(),
        ).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        try {
            val reply = CompletableFuture.supplyAsync { process.inputReader().readLine() }
            assertEquals(expected, reply.get(20, TimeUnit.SECONDS))
            whileRunning()
        } finally {
            process.destroyForcibly()
            assertTrue(process.waitFor(20, TimeUnit.SECONDS))
        }
    }
}
