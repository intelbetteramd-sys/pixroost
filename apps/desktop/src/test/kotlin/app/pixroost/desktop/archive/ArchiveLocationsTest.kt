package app.pixroost.desktop.archive

import app.pixroost.desktop.library.DesktopLibrarySourcesFixture
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArchiveLocationsTest {
    @Test
    fun `a nested external mount cannot inherit the internal root status`() {
        val pictures = Path.of("/home/user/Pictures")
        val lines = listOf(
            "1 0 8:1 / / rw",
            "2 1 0:7 / /home rw",
            "3 1 8:2 / /local\\040disk rw",
            "4 1 8:3 / /backup rw",
            "5 4 0:8 / /backup/Pixroost rw",
            "invalid",
        )
        val options = ArchiveLocations.linuxMounts(pictures, lines) { it.startsWith("8:") }
        assertEquals(listOf(Path.of("/local disk/Pixroost")), options.candidates)
        assertNull(options.fallback)
    }

    @Test
    fun `pictures is the fallback on a local home mount`() {
        val pictures = Path.of("/home/user/Pictures")
        val result = ArchiveLocations.linuxMounts(pictures, listOf("1 0 8:1 / / rw")) { true }
        assertEquals(pictures.resolve("Pixroost"), result.fallback)
        assertEquals(listOf(result.fallback), result.candidates)
    }

    @Test
    fun `windows native probes do not treat an arbitrary directory as a drive`() {
        if (System.getProperty("os.name").startsWith("Windows")) {
            DesktopLibrarySourcesFixture().use { fixture ->
                assertFalse(WindowsArchiveVolumes.internal(fixture.root))
                assertTrue(WindowsArchiveVolumes.pictures(fixture.root).isAbsolute)
                WindowsCloudRoots.provider(fixture.root)
            }
        }
    }
}
