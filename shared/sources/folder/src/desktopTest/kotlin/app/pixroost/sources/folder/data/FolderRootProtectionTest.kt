package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.InvalidCursorError
import app.pixroost.core.result.StorageError
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.SyncMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.DirectoryStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.WatchService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FolderRootProtectionTest {
    @Test
    fun `replacement blocks full delta and watcher before tree access until original returns`() = runBlocking {
        FolderFixture().use { fixture ->
            fixture.write("nested/old.jpg", "original")
            val root = fixture.root
            val selected = FolderMediaSource.selectedRootIdentity(root)
            val access = CountingAccess()
            fun source(expected: String?) = FolderMediaSource(
                1,
                NioFolderFiles(1, root, access),
                DefaultDispatcherProvider,
                FolderWatcher(root, DefaultDispatcherProvider, access),
                expected,
            )
            val active = source(null)
            val hints = active.invalidations()
            val full = assertIs<AppResult.Success<ChangeBatch>>(active.changes().single()).value
            val cursor = assertNotNull(full.nextCursor)
            assertEquals(selected, active.attachedRootIdentity)
            assertEquals(2, access.listings)
            assertEquals(1, access.opens)
            access.listings = 0
            access.opens = 0

            val original = Files.move(root, fixture.outside.resolve("saved"))
            fixture.write("nested/new.jpg", "unselected")
            val restored = source(selected)
            assertEquals(AppResult.Failure(InvalidCursorError()), active.changes(cursor).single())
            assertEquals(AppResult.Failure(StorageError()), restored.changes(cursor).single())
            for (candidate in listOf(active, restored)) {
                assertEquals(AppResult.Failure(StorageError()), candidate.changes().single())
                assertEquals(selected, candidate.attachedRootIdentity)
            }
            withTimeout(10_000) {
                assertIs<AppResult.Failure>(hints.first())
                assertIs<AppResult.Failure>(restored.invalidations().first())
            }
            assertEquals(0, access.listings)
            assertEquals(0, access.opens)
            assertEquals(0, access.registrations)

            Files.move(root, fixture.outside.resolve("replacement"))
            Files.move(original, root)
            val delta = assertIs<AppResult.Success<ChangeBatch>>(active.changes(cursor).single()).value
            assertEquals(SyncMode.DELTA, delta.mode)
            assertTrue(delta.upserts.isEmpty() && delta.removed.isEmpty())
            val resumed = assertIs<AppResult.Success<ChangeBatch>>(restored.changes().single()).value
            assertEquals(full.upserts, resumed.upserts)
            assertIs<AppResult.Success<Unit>>(withTimeout(10_000) { restored.invalidations().first() })
            assertEquals(2, access.registrations)
        }
    }

    @Test
    fun `a different root returned after verification cannot publish a checkpoint`() = runBlocking {
        val files = FolderSourceFake()
        val source = FolderMediaSource(1, files, DefaultDispatcherProvider, null, "root-1")
        files.beforeScan = { files.snapshot = FolderSnapshot("changed", emptyList()) }
        assertEquals(AppResult.Failure(StorageError()), source.changes().single())
        assertEquals("root-1", source.attachedRootIdentity)
    }

    @Test
    fun `watcher rejects a replacement while opening the stream before requesting its iterator`() = runBlocking {
        FolderFixture().use { fixture ->
            var opened = false
            var iterated = false
            val access = object : NioFolderAccess() {
                override fun entries(path: Path): DirectoryStream<Path> {
                    Files.move(path, fixture.outside.resolve("saved"))
                    fixture.write("foreign.jpg", "foreign")
                    val stream = super.entries(path)
                    opened = true
                    return object : DirectoryStream<Path> by stream {
                        override fun iterator(): MutableIterator<Path> {
                            iterated = true
                            return stream.iterator()
                        }
                    }
                }
            }
            val watcher = FolderWatcher(fixture.root, DefaultDispatcherProvider, access)
            assertIs<AppResult.Failure>(withTimeout(10_000) { watcher.events().first() })
            assertTrue(opened)
            assertTrue(!iterated)
        }
    }

    private class CountingAccess : NioFolderAccess() {
        var listings = 0
        var opens = 0
        var registrations = 0

        override fun entries(path: Path) = super.entries(path.also { listings++ })

        override fun open(path: Path) = super.open(path.also { opens++ })

        override fun register(path: Path, service: WatchService) =
            super.register(path.also { registrations++ }, service)
    }
}
