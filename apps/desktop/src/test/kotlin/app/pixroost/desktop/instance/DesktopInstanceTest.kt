package app.pixroost.desktop.instance

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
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
    fun `quit during startup is delivered when the application starts listening`() = runBlocking {
        if (File.separatorChar != '\\') return@runBlocking
        val name = "PixroostTest-${UUID.randomUUID()}"
        val owner = requireNotNull(DesktopInstance.tryAcquire(name))
        owner.use {
            assertEquals(0, DesktopInstance.quitExitCode(arrayOf("--quit")) { name })
            var requests = 0
            withTimeout(5_000) { it.listenForQuit { requests++ } }
            assertEquals(1, requests)
            assertNull(DesktopInstance.tryAcquire(name))
        }
        requireNotNull(DesktopInstance.tryAcquire(name)).close()
    }
}
