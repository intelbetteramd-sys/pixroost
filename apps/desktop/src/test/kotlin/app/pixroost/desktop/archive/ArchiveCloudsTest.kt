package app.pixroost.desktop.archive

import kotlinx.serialization.json.JsonPrimitive
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ArchiveCloudsTest {
    private val home = Files.createTempDirectory("archive-clouds-")
    private val linux = home.resolve(".dropbox/info.json")
    private val windows = home.resolve("Local/Dropbox/info.json")

    @AfterTest
    fun cleanUp() {
        for (file in listOf(linux, windows)) {
            Files.deleteIfExists(file)
            Files.deleteIfExists(file.parent)
        }
        Files.deleteIfExists(home.resolve("Local"))
        Files.delete(home)
    }

    @Test
    fun `defaults match roots and descendants only`() {
        val roots = mapOf(
            "OneDrive" to ArchiveCloud.ONEDRIVE,
            "Dropbox" to ArchiveCloud.DROPBOX,
            "Yandex.Disk" to ArchiveCloud.YANDEX,
            "YandexDisk" to ArchiveCloud.YANDEX,
            "Google Drive" to ArchiveCloud.GOOGLE_DRIVE,
            "Cloud Mail.Ru" to ArchiveCloud.MAIL_RU,
            "iCloudDrive" to ArchiveCloud.ICLOUD,
        )
        for ((name, cloud) in roots) {
            assertEquals(cloud, detect(name))
            assertEquals(cloud, detect("$name/Pictures/New"))
            assertNull(detect("${name}Backup"))
            assertNull(detect("Photos/$name"))
        }
        assertNull(detect("Dropbox/../Local"))
        assertNull(detect(""))
        if (home.fileSystem.separator == "/") assertNull(detect("dropbox"))
    }

    @Test
    fun `OneDrive uses each environment variable and moved accounts`() {
        val moved = home.resolve("Work").toString()
        for (key in listOf("OneDrive", "OneDriveConsumer", "OneDriveCommercial")) {
            val environment = mapOf(key to moved)
            assertEquals(ArchiveCloud.ONEDRIVE, detect("Work/New", environment))
            assertNull(detect("Work2", environment))
        }
        assertEquals(ArchiveCloud.ONEDRIVE, detect("Work", emptyMap(), listOf("relative", moved)))
        assertNull(detect("Work", mapOf("OneDrive" to "Work")))
    }

    @Test
    fun `Dropbox reads both accounts and ignores invalid entries`() {
        val personal = JsonPrimitive(home.resolve("Фотографии").toString())
        val business = JsonPrimitive(home.resolve("Office").toString())
        Files.createDirectories(linux.parent)
        Files.writeString(
            linux,
            """{"bad":[],"personal":{"path":$personal},"business":{"path":$business}}""",
        )
        assertEquals(ArchiveCloud.DROPBOX, detect("Фотографии/New"))
        assertEquals(ArchiveCloud.DROPBOX, detect("Office"))
        assertNull(detect("Office2"))
        Files.writeString(linux, """{"metadata":{"path":$business},"personal":{"path":"Office"}}""")
        assertNull(detect("Office"))
        Files.writeString(linux, "{")
        assertNull(detect("Office"))
        assertEquals(ArchiveCloud.YANDEX, detect("YandexDisk"))
    }

    @Test
    fun `Windows checks both Dropbox locations`() {
        Files.createDirectories(windows.parent)
        val root = JsonPrimitive(home.resolve("Moved").toString())
        Files.writeString(windows, """{"personal":{"path":$root}}""")
        for (key in listOf("APPDATA", "LOCALAPPDATA")) {
            val environment = mapOf(key to home.resolve("Local").toString())
            assertEquals(ArchiveCloud.DROPBOX, detect("Moved/New", environment))
        }
    }

    @Test
    fun `Cloud Files uses existing parent and preserves unknown providers`() {
        val probe = { name: String ->
            detect("Dropbox/New", emptyMap()) { existing ->
                assertEquals(home, existing)
                name
            }
        }
        assertEquals(ArchiveCloud.ONEDRIVE, probe("Microsoft OneDrive"))
        assertEquals(ArchiveCloud.GOOGLE_DRIVE, probe("Google Drive"))
        assertEquals(ArchiveCloud.OTHER, probe("Dropbox Clone"))
        assertEquals(ArchiveCloud.OTHER, probe(""))
    }

    private fun detect(
        relative: String,
        environment: Map<String, String>? = null,
        accounts: List<String> = emptyList(),
        provider: (Path) -> String? = { null },
    ): ArchiveCloud? = ArchiveClouds.detect(
        home.resolve(relative),
        home,
        windowsEnvironment = environment,
        provider = provider,
        accounts = { accounts },
    )
}
