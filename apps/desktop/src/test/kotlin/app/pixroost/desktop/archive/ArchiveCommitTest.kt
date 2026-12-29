package app.pixroost.desktop.archive

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.library.DesktopLibrarySourcesFixture
import app.pixroost.sources.folder.data.ArchiveDirectoryIdentity
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

class ArchiveCommitTest {
    @Test
    fun `cancellation after flushing the staged record leaves the first choice intact`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            val profile = fixture.privateDirectory
            val store = ArchiveStore(profile)
            val api =
                DesktopArchive(store, ArchiveInspector(profile, { emptyList() }, { null }), DefaultDispatcherProvider)
            val ready = assertIs<ArchiveCheck.Ready>(api.inspect(fixture.root))
            val saved = assertNotNull(api.confirm(ready).getOrNull())
            val changed =
                ArchiveSettings(saved.path, saved.identity, ArchiveLayout.preset(ArchiveLayout.Kind.YEAR), null)
            var staged = false
            val job = launch {
                store.write(changed) {
                    staged = true
                    cancel()
                }
                fail("Cancelled write completed")
            }
            job.join()
            assertTrue(staged && job.isCancelled)
            assertEquals(ArchiveLayout.Kind.YEAR_MONTH, assertNotNull(store.read()).layout.kind)
            assertEquals(listOf(profile.resolve(ArchiveStore.FILE_NAME)), Files.list(profile).use { it.toList() })
        }
    }

    @Test
    fun `an alternative mount of the profile cannot be selected as the archive parent`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            val profile = fixture.privateDirectory
            val alias = fixture.root
            val inspector = ArchiveInspector(
                profile,
                { emptyList() },
                { null },
                directory = { ArchiveDirectoryIdentity.inspect(if (it == alias) profile else it) },
            )
            assertEquals(ArchiveCheck.Blocked.PRIVATE_STORAGE, inspector.inspect(alias))
            assertEquals(ArchiveCheck.Blocked.PRIVATE_STORAGE, inspector.inspect(alias.resolve("new")))
        }
    }

    @Test
    fun `a bind of a nested directory cannot hide the profile or a connected source`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            val profile = fixture.privateDirectory
            val alias = fixture.root
            val source = Files.createDirectory(profile.resolveSibling("source"))
            val volume = profile.root
            fun mountOf(folder: java.nio.file.Path): ArchiveMounts {
                val hidden = volume.relativize(folder).toString().replace('\\', '/').replace(" ", "\\040")
                val point = alias.toString().replace('\\', '/').replace(" ", "\\040")
                val root = volume.toString().replace('\\', '/')
                return ArchiveMounts.parse(
                    listOf("1 0 8:1 / $root rw", "2 1 8:1 /$hidden/cache $point rw"),
                )
            }
            val inspector = ArchiveInspector(profile, { listOf(source) }, { null })
            val proposed = alias.resolve("Archive")
            assertEquals(ArchiveCheck.Blocked.PRIVATE_STORAGE, inspector.inspect(proposed, mounts = mountOf(profile)))
            val choice = assertIs<ArchiveCheck.Ready>(inspector.inspect(proposed, mounts = mountOf(source)))
            assertTrue(choice.overlapsSource)
        }
    }

    @Test
    fun `alternative mounts count as the same source even if the spelling differs`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            val root = fixture.root
            val child = Files.createDirectory(root.resolve("child"))
            val alias = Files.createDirectory(root.resolveSibling("alias"))
            var source = root
            val inspector = ArchiveInspector(
                fixture.privateDirectory,
                { listOf(source) },
                { null },
                directory = { ArchiveDirectoryIdentity.inspect(if (it == alias) root else it) },
            )
            assertTrue(assertIs<ArchiveCheck.Ready>(inspector.inspect(alias.resolve("new"))).overlapsSource)
            source = child
            assertTrue(assertIs<ArchiveCheck.Ready>(inspector.inspect(alias)).overlapsSource)
            source = alias
            assertTrue(assertIs<ArchiveCheck.Ready>(inspector.inspect(child)).overlapsSource)
        }
    }
}
