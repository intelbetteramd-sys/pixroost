package app.pixroost.desktop.archive

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.archive.ArchiveCheck.Blocked
import app.pixroost.desktop.archive.ArchiveCheck.Ready
import app.pixroost.desktop.archive.ArchiveSettings.Answer
import app.pixroost.desktop.library.DesktopLibraryRuntime
import app.pixroost.desktop.library.DesktopLibrarySourcesFixture
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopArchiveTest {
    private val fixture = DesktopLibrarySourcesFixture()
    private val profile = fixture.privateDirectory
    private val root = fixture.root
    private val archive = root.resolve("Фотографии")
    private val store = ArchiveStore(profile)
    private var cloud: ArchiveCloud? = null
    private var sources = emptyList<Path>()
    private var space = 12_000_000_000L
    private var writable = true

    private fun service() = DesktopArchive(
        store,
        ArchiveInspector(profile, { sources }, { cloud }, { space }, { writable }),
        DefaultDispatcherProvider,
    )

    @AfterTest
    fun close() = fixture.close()

    @Test
    fun `preview is read only and cancellation never replaces a confirmed choice`() = runBlocking {
        val api = service()
        assertNull(assertIs<AppResult.Success<*>>(api.restore()).value)
        val choice = assertIs<Ready>(api.inspect(archive))
        assertTrue(choice.needsCreation)
        assertFalse(Files.exists(archive))
        assertFalse(Files.exists(profile.resolve(ArchiveStore.FILE_NAME)))
        val custom = assertNotNull(ArchiveLayout.custom("{год}/{месяц}/{имя}"))
        assertIs<AppResult.Success<*>>(api.confirm(choice, custom, Answer.Synced(ArchiveCloud.YANDEX)))
        assertTrue(Files.isDirectory(archive))
        assertIs<ArchiveCheck.Cancelled>(api.inspect(null))
        api.inspect(root)
        val saved = assertNotNull(service().restore().getOrNull())
        assertEquals(archive, saved.settings.path)
        assertEquals(custom.template, saved.settings.layout.template)
        assertEquals(ArchiveCloud.YANDEX, saved.cloud)
        assertFalse(saved.needsCloudQuestion)
        assertFalse(saved.settings.toString().contains(archive.toString()))
    }

    @Test
    fun `the same selection can be updated and unknown remains distinct from ordinary and unanswered`() = runBlocking {
        val api = service()
        val choice = assertIs<Ready>(api.inspect(root))
        api.confirm(choice)
        assertTrue(assertNotNull(service().restore().getOrNull()).needsCloudQuestion)
        api.confirm(choice, answer = Answer.Unknown)
        assertEquals(Answer.Unknown, store.read()?.answer)
        api.confirm(choice, ArchiveLayout.preset(ArchiveLayout.Kind.DEVICE), Answer.Local)
        cloud = ArchiveCloud.ONEDRIVE
        val moved = assertNotNull(service().restore().getOrNull())
        assertEquals(ArchiveLayout.Kind.DEVICE, moved.settings.layout.kind)
        assertEquals(ArchiveCloud.ONEDRIVE, moved.cloud)
        assertFalse(moved.needsCloudQuestion)
    }

    @Test
    fun `an offline or substituted directory never resets the selection or recreates the folder`() = runBlocking {
        val api = service()
        val saved = assertNotNull(api.confirm(assertIs<Ready>(api.inspect(root))).getOrNull())
        val offline = Files.move(root, root.resolveSibling("offline"))
        assertEquals(Blocked.UNAVAILABLE, service().restore().getOrNull()?.check)
        assertFalse(Files.exists(root))
        Files.createDirectory(root)
        assertEquals(Blocked.REPLACED, service().restore().getOrNull()?.check)
        assertEquals(saved.identity, store.read()?.identity)
        Files.move(root, root.resolveSibling("replacement"))
        Files.move(offline, root)
        assertIs<Ready>(service().restore().getOrNull()?.check)
        Unit
    }

    @Test
    fun `identity or warning changes after preview fail before creating an archive`() = runBlocking {
        val api = service()
        val previous = Files.createDirectory(profile.resolveSibling("other"))
        api.confirm(assertIs<Ready>(api.inspect(previous)))
        val choice = assertIs<Ready>(api.inspect(archive))
        sources = listOf(root)
        assertIs<AppResult.Failure>(api.confirm(choice))
        sources = emptyList()
        cloud = ArchiveCloud.DROPBOX
        assertIs<AppResult.Failure>(api.confirm(choice))
        cloud = null
        fixture.replaceRootWithEmptyFolder()
        assertIs<AppResult.Failure>(api.confirm(choice))
        assertEquals(previous, store.read()?.path)
        assertFalse(Files.exists(archive))
    }

    @Test
    fun `inaccessible and private paths cannot be selected`() = runBlocking {
        val api = service()
        assertEquals(Blocked.INVALID_PATH, api.inspect(Path.of("relative")))
        assertEquals(Blocked.INVALID_PATH, api.inspect(root.resolve("../private")))
        assertEquals(Blocked.PRIVATE_STORAGE, api.inspect(profile))
        assertEquals(Blocked.PRIVATE_STORAGE, api.inspect(profile.parent))
        assertEquals(Blocked.PRIVATE_STORAGE, api.inspect(profile.resolve("cache")))
        assertEquals(Blocked.UNAVAILABLE, api.inspect(Files.createFile(root.resolve("file"))))
        writable = false
        assertEquals(Blocked.NOT_WRITABLE, api.inspect(root))
        writable = true
        space = 0
        assertEquals(Blocked.NO_SPACE, api.inspect(root))
        space = 3_000_000_000
        assertTrue(assertIs<Ready>(api.inspect(root)).lowSpace)
        space = 5_000_000_000
        assertFalse(assertIs<Ready>(api.inspect(root)).lowSpace)
    }

    @Test
    fun `registration overlaps are reported in both directions without changing files or sources`() = runBlocking {
        fixture.writePhoto("original.png")
        val media = root.resolve("original.png")
        val bytes = Files.readAllBytes(media)
        val nested = Files.createDirectory(archive)
        fixture.withSession {
            val api = DesktopArchive(
                store,
                ArchiveInspector(profile, folders::connectedPaths, { null }),
                DefaultDispatcherProvider,
            )
            folders.connect(nested)
            assertTrue(assertIs<Ready>(api.inspect(root)).overlapsSource)
            assertTrue(assertIs<Ready>(api.inspect(nested)).overlapsSource)
            assertTrue(assertIs<Ready>(api.inspect(nested.resolve("child"))).overlapsSource)
            assertFalse(assertIs<Ready>(api.inspect(root.resolve("Фотографии2"))).overlapsSource)
            val choice = assertIs<Ready>(api.inspect(root))
            assertTrue(choice.nonEmpty)
            assertIs<AppResult.Success<*>>(api.confirm(choice))
            assertEquals(1, database.sourceDao().getAll().size)
            assertTrue(bytes.contentEquals(Files.readAllBytes(media)))
        }
    }

    @Test
    fun `a failed settings write leaves user content alone`() = runBlocking {
        val api = service()
        fixture.writePhoto("untouched.png")
        val saved = profile.resolve(ArchiveStore.FILE_NAME)
        Files.createDirectory(saved)
        Files.createFile(saved.resolve("blocked"))
        assertIs<AppResult.Failure>(api.confirm(assertIs<Ready>(api.inspect(root))))
        assertTrue(Files.isRegularFile(root.resolve("untouched.png")))
        assertEquals(listOf(saved), Files.list(profile).use { it.toList() })
    }

    @Test
    fun `corrupt preferences never cause a silent fallback or a write`() = runBlocking {
        val file = Files.writeString(profile.resolve(ArchiveStore.FILE_NAME), "{bad")
        assertIs<AppResult.Failure>(service().restore())
        assertEquals("{bad", Files.readString(file))
    }

    @Test
    fun `a fresh runtime restores the archive without registering a source`() = runBlocking {
        service().confirm(assertIs<Ready>(service().inspect(root)))
        assertNotNull(DesktopLibraryRuntime.open(profile)).use { runtime ->
            val saved = assertNotNull(runtime.archive.restore().getOrNull())
            assertEquals(root, saved.settings.path)
            assertIs<Ready>(saved.check)
            assertEquals(0, runtime.connections.state.value.connectedSources)
        }
    }
}
