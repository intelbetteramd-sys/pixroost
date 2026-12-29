package app.pixroost.desktop.archive

import kotlinx.serialization.json.JsonPrimitive
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ArchiveCloudsTest {
    private val home = Files.createTempDirectory("archive-clouds-").toRealPath()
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
    fun `Linux resolves linked Dropbox and default roots before matching a missing archive`() {
        if (home.fileSystem.separator != "/") return
        val data = Files.createDirectory(home.resolve("data"))
        val alias = home.resolve("moved")
        val standard = home.resolve("YandexDisk")
        try {
            Files.createSymbolicLink(alias, data.fileName)
            Files.createDirectories(linux.parent)
            val root = JsonPrimitive(alias.toString())
            Files.writeString(linux, """{"personal":{"path":$root}}""")
            assertEquals(ArchiveCloud.DROPBOX, detect("data/Pixroost"))
            assertNull(detect("data-copy/Pixroost"))

            Files.delete(linux)
            val environment = mapOf("OneDrive" to alias.toString())
            assertEquals(ArchiveCloud.ONEDRIVE, detect("data/Pixroost", environment))
            assertEquals(ArchiveCloud.ONEDRIVE, detect("data/Pixroost", emptyMap(), listOf(alias.toString())))
            Files.createSymbolicLink(standard, data)
            assertEquals(ArchiveCloud.YANDEX, detect("data/Pixroost"))
        } finally {
            Files.deleteIfExists(standard)
            Files.deleteIfExists(alias)
            Files.delete(data)
        }
    }

    @Test
    fun `Linux excludes network mounts even behind a local link`() {
        if (home.fileSystem.separator != "/") return
        val data = Files.createDirectory(home.resolve("remote files"))
        val link = home.resolve("Dropbox")
        try {
            Files.createSymbolicLink(link, data)
            val mount = data.toString().replace(" ", "\\040")
            val lines = listOf("device / ext4 rw 0 0", "server:/photos $mount nfs4 rw 0 0")
            val excluded = ArchiveCloudPaths.excludedMounts(lines)
            assertEquals(listOf(data), excluded)
            val paths = ArchiveCloudPaths(home) { path -> excluded.none { path.startsWith(it) } }
            assertNull(paths.canonical(link))
        } finally {
            Files.deleteIfExists(link)
            Files.delete(data)
        }
    }

    @Test
    fun `UNC roots never reach the drive probe`() {
        if (home.fileSystem.separator != "\\") return
        val paths = ArchiveCloudPaths(home) { error("Unexpected drive query") }
        assertNull(paths.canonical(Path.of("""\\server\share\Dropbox""")))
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
        ArchiveCloudPaths(home) { true },
        windowsEnvironment = environment,
        provider = provider,
        accounts = { accounts },
    )
}
