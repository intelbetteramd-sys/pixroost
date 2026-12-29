package app.pixroost.desktop.archive

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.desktop.library.DesktopLibrarySourcesFixture
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

class ArchiveSuggestionTest {
    private val fixture = DesktopLibrarySourcesFixture()
    private val parent = fixture.root
    private val profile = fixture.privateDirectory
    private val small = candidate("first")
    private val big = candidate("second")
    private val fallback = candidate("Pictures")
    private val hidden = candidate("cloud")
    private val storage = ArchiveStore(profile)

    private fun candidate(name: String): Path = Files.createDirectory(parent.resolve(name)).resolve("Pixroost")

    private fun service(options: List<Path>, alternative: Path? = fallback) = DesktopArchive(
        storage,
        ArchiveInspector(
            profile,
            { emptyList() },
            cloud = { if (it.startsWith(hidden.parent)) ArchiveCloud.ONEDRIVE else null },
            space = { if (it == small.parent) 20_000_000_000L else 90_000_000_000L },
        ),
        DefaultDispatcherProvider,
    ) { ArchiveLocations(options, alternative) }

    @AfterTest
    fun close() = fixture.close()

    @Test
    fun `suggestions prefer most usable space outside cloud roots without creating anything`() = runBlocking {
        assertEquals(big, service(listOf(hidden, small, big)).suggest()?.path)
        assertEquals(small, service(listOf(hidden, small)).suggest()?.path)
        assertEquals(fallback, service(listOf(hidden, profile)).suggest()?.path)
        assertNull(service(emptyList(), hidden).suggest())
        assertNull(storage.read())
        assertFalse(Files.exists(big))
    }

    @Test
    fun `missing Pictures is created only on confirmation and no other missing ancestor is invented`() = runBlocking {
        val photos = parent.resolve("Images/Pixroost")
        val inspector = ArchiveInspector(profile, { emptyList() }, { null }, defaultPictures = photos)
        val api = DesktopArchive(storage, inspector, DefaultDispatcherProvider) {
            ArchiveLocations(emptyList(), photos)
        }
        val ready = requireNotNull(api.suggest())
        assertFalse(Files.exists(photos.parent))
        assertEquals(ArchiveCheck.Blocked.UNAVAILABLE, api.inspect(parent.resolve("offline/Pixroost")))
        api.confirm(ready)
        assertEquals(photos, storage.read()?.path)
    }

    @Test
    fun `an unreadable source list does not turn an unknown overlap into an approved archive`() = runBlocking {
        val inspector = ArchiveInspector(profile, { error("Unavailable") }, { null })
        assertEquals(ArchiveCheck.Blocked.UNAVAILABLE, inspector.inspect(parent))
    }

    @Test
    fun `creating a directory elsewhere before confirmation invalidates the suggestion`() = runBlocking {
        val api = service(listOf(big))
        val choice = requireNotNull(api.suggest())
        Files.createDirectory(big)
        Files.createFile(big.resolve("keep"))
        assertIs<AppResult.Failure>(api.confirm(choice))
        assertNull(storage.read())
    }

    @Test
    fun `links cannot redirect an archive into a different folder or the profile`() = runBlocking {
        if (parent.fileSystem.separator != "/") return@runBlocking
        val link = Files.createSymbolicLink(parent.resolve("redirect"), profile)
        val api = service(listOf(link, link.resolve("nested")))
        assertEquals(ArchiveCheck.Blocked.UNAVAILABLE, api.inspect(link))
        assertEquals(ArchiveCheck.Blocked.UNAVAILABLE, api.inspect(link.resolve("nested")))
        assertEquals(fallback, api.suggest()?.path)
        assertFalse(Files.exists(profile.resolve("nested")))
    }
}
