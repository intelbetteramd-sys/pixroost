package app.pixroost.desktop.shell

import app.pixroost.desktop.DesktopConstants
import app.pixroost.desktop.library.DesktopLibrarySourcesFixture
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LinuxWindowRequestsTest {
    @Test
    fun `only the profile lock requests activation and no file contents change`() {
        DesktopLibrarySourcesFixture().use { fixture ->
            val dir = fixture.privateDirectory
            assertFalse(LinuxWindowRequests.request(dir))
            val marker = Files.writeString(dir.resolve(DesktopConstants.PROFILE_LOCK_FILE), "unchanged")
            val show = CountDownLatch(1)
            requireNotNull(LinuxWindowRequests.listen(dir, show::countDown)).use {
                Files.writeString(dir.resolve("other"), "ignore")
                assertFalse(show.await(700, TimeUnit.MILLISECONDS))
                assertTrue(LinuxWindowRequests.request(dir))
                assertTrue(show.await(5, TimeUnit.SECONDS))
                assertEquals("unchanged", Files.readString(marker))
            }
        }
    }
}
