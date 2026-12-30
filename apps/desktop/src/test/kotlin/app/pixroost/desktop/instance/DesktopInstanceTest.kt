package app.pixroost.desktop.instance

import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class DesktopInstanceTest {
    @Test
    fun `normal and invalid arguments never look up a quit target`() {
        assertNull(DesktopInstance.quitExitCode(emptyArray()) { fail("Unexpected lookup") })
        assertEquals(2, DesktopInstance.quitExitCode(arrayOf("--quit", "other")) { fail("Unexpected lookup") })
    }

    @Test
    fun `quit does not start a new application when absent or unsupported`() {
        val expected = if (File.separatorChar == '\\') 0 else 1
        assertEquals(expected, DesktopInstance.quitExitCode(arrayOf("--quit")) { "PixroostTest-${UUID.randomUUID()}" })
        assertEquals(1, DesktopInstance.quitExitCode(arrayOf("--quit")) { throw IOException() })
    }

    @Test
    fun `a delayed login launch never opens an existing window but manual launch still does`() {
        if (File.separatorChar != '\\') return
        val name = "PixroostTest-${UUID.randomUUID()}"
        requireNotNull(WindowsInstance.tryAcquire(name)).use { owner ->
            assertNull(DesktopInstance.tryAcquire(name, activateExisting = false))
            assertEquals(WindowsInstance.Signal.NONE, owner.awaitSignal(0))
            assertNull(DesktopInstance.tryAcquire(name))
            assertEquals(WindowsInstance.Signal.SHOW, owner.awaitSignal(0))
        }
    }

    @Test
    fun `second launch reaches onShow on the EDT and leaves the listener active`() {
        if (File.separatorChar != '\\') return
        val name = "PixroostTest-${UUID.randomUUID()}"
        requireNotNull(DesktopInstance.tryAcquire(name)).use { owner ->
            val calls = LinkedBlockingQueue<String>()
            assertNull(DesktopInstance.tryAcquire(name))
            owner.listenForQuit(
                onQuit = { calls.add("quit") },
                onShow = { calls.add(if (SwingUtilities.isEventDispatchThread()) "show" else "wrong thread") },
            ).use {
                assertEquals("show", calls.poll(5, TimeUnit.SECONDS))
                assertNull(DesktopInstance.tryAcquire(name))
                assertEquals("show", calls.poll(5, TimeUnit.SECONDS))
                assertEquals(0, DesktopInstance.quitExitCode(arrayOf("--quit")) { name })
                assertEquals("quit", calls.poll(5, TimeUnit.SECONDS))
            }
        }
    }

    @Test
    fun `quit during startup is delivered when the application starts listening`() {
        if (File.separatorChar != '\\') return
        val name = "PixroostTest-${UUID.randomUUID()}"
        val owner = requireNotNull(DesktopInstance.tryAcquire(name))
        owner.use {
            assertEquals(0, DesktopInstance.quitExitCode(arrayOf("--quit")) { name })
            val received = CountDownLatch(1)
            it.listenForQuit { received.countDown() }.use {
                assertTrue(received.await(5, TimeUnit.SECONDS))
            }
            assertNull(DesktopInstance.tryAcquire(name))
        }
        requireNotNull(DesktopInstance.tryAcquire(name)).close()
    }
}
