package app.pixroost.desktop.shell

import app.pixroost.desktop.DesktopConstants
import app.pixroost.desktop.library.DesktopLibrarySourcesFixture
import app.pixroost.desktop.shell.LinuxWindowRequests.Channel
import java.awt.EventQueue
import java.nio.file.Files
import java.util.concurrent.CompletableFuture
import java.util.concurrent.LinkedBlockingQueue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.TimeSource

class LinuxWindowRequestsTest {
    @Test
    fun `each receipt follows show on the EDT and leaves the lock untouched`() {
        DesktopLibrarySourcesFixture().use { fixture ->
            val dir = fixture.privateDirectory
            val lock = Files.writeString(dir.resolve(DesktopConstants.PROFILE_LOCK_FILE), "unchanged")
            val modified = Files.getLastModifiedTime(lock)
            val calls = LinkedBlockingQueue<Boolean>()
            val owner = Channel(dir, "one", "wayland-0", ":0")
            owner.listen { calls.add(EventQueue.isDispatchThread()) }.use {
                Files.writeString(dir.resolve("other"), "ignore")
                repeat(2) {
                    assertTrue(Channel(dir, "one", "wayland-0", ":0").request())
                    assertEquals(true, calls.poll())
                }
                assertTrue(calls.isEmpty())
                assertEquals(modified, Files.getLastModifiedTime(lock))
                assertEquals("unchanged", Files.readString(lock))
            }
        }
    }

    @Test
    fun `concurrent launches can share the latest receipt`() {
        DesktopLibrarySourcesFixture().use { fixture ->
            val channel = Channel(fixture.privateDirectory, "one", "", ":0")
            channel.listen {}.use {
                val first = CompletableFuture.supplyAsync { channel.request() }
                val second = channel.request()
                assertTrue(first.join())
                assertTrue(second)
            }
        }
    }

    @Test
    fun `a previous receipt cannot confirm a launch after the owner stopped`() {
        DesktopLibrarySourcesFixture().use { fixture ->
            val channel = Channel(fixture.privateDirectory, "one", "", ":0")
            channel.listen {}.use { assertTrue(channel.request()) }
            val start = TimeSource.Monotonic.markNow()
            assertFalse(channel.request())
            assertTrue(start.elapsedNow().inWholeSeconds >= 1)
        }
    }

    @Test
    fun `another session on the same display cannot show the window`() {
        DesktopLibrarySourcesFixture().use { fixture ->
            val dir = fixture.privateDirectory
            val calls = LinkedBlockingQueue<Unit>()
            Channel(dir, "one", "wayland-0", ":0").listen { calls.add(Unit) }.use {
                assertFalse(Channel(dir, "two", "wayland-0", ":0").request())
                assertTrue(calls.isEmpty())
            }
        }
    }

    @Test
    fun `a symbolic link cannot redirect a request`() {
        if (!LinuxWindowRequests.supported) return
        DesktopLibrarySourcesFixture().use { fixture ->
            val dir = fixture.privateDirectory
            val channel = Channel(dir, "one", "", ":0")
            channel.listen {}.use { assertTrue(channel.request()) }
            val marker = Files.newDirectoryStream(dir, ".show-*").use { it.single() }
            Files.move(marker, dir.resolve("original"))
            Files.createSymbolicLink(marker, fixture.root)
            val modified = Files.getLastModifiedTime(fixture.root)
            assertFalse(channel.request())
            assertEquals(modified, Files.getLastModifiedTime(fixture.root))
        }
    }
}
