package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.applyPixroostDefaults
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.InstanceState
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus
import app.pixroost.database.pixroostDatabaseBuilder
import app.pixroost.library.data.LibraryRepository
import app.pixroost.sources.api.data.ScanConstants
import app.pixroost.sources.api.domain.MediaSource
import app.pixroost.sources.api.domain.model.SyncCursor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock

class PagedFolderIndexTest {
    @Test
    fun `cancelling between real folder pages keeps the old visible set across restart`() = runTest {
        val directory = Files.createTempDirectory("pixroost-paged-").toFile()
        fun open() = pixroostDatabaseBuilder(directory).applyPixroostDefaults(DefaultDispatcherProvider).build()
        val files = FolderSourceFake()
        val size = ScanConstants.PAGE_SIZE + 10
        var database = open()
        try {
            database.sourceDao().insert(
                SourceEntity(kind = SourceKind.LOCAL_FOLDER, title = "A", status = SourceStatus.OK),
            )
            val library = LibraryRepository(database, Clock.System)
            files.snapshot = FolderSnapshot("root-1", listOf(files.media("old")))
            assertIs<AppResult.Success<Unit>>(library.synchronize(files.source(testScheduler)))
            val saved = assertNotNull(database.sourceDao().getById(1)?.lastSyncAt)
            files.snapshot = FolderSnapshot("root-1", List(size) { files.media("new-$it") })
            // A new connector rejects the old cursor. The repository falls back to a real paged FULL.
            val source = files.source(testScheduler)
            var pages = 0
            val stopped = object : MediaSource by source {
                override fun changes(cursor: SyncCursor?) = source.changes(cursor).onEach {
                    if (it is AppResult.Success && ++pages == 2) throw CancellationException("Second page")
                }
            }
            assertFailsWith<CancellationException> { library.synchronize(stopped) }
            assertEquals(2, pages)
            database.close()
            database = open()
            val restarted = LibraryRepository(database, Clock.System)
            assertUnpublished(database, restarted, saved)
            assertIs<AppResult.Success<Unit>>(restarted.synchronize(files.source(testScheduler)))
            assertEquals(size.toLong(), restarted.getTimeline(TimeZone.UTC).single().count)
            assertEquals(InstanceState.MISSING, database.instanceDao().findBySourceAndKey(1, "old")?.state)
            assertNotNull(database.sourceDao().getById(1)?.syncCursor)
        } finally {
            database.close()
            check(directory.deleteRecursively())
        }
    }

    private suspend fun assertUnpublished(database: PixroostDatabase, library: LibraryRepository, saved: Long) {
        val dao = database.instanceDao()
        assertEquals(ScanConstants.PAGE_SIZE + 1, dao.countBySource(1))
        assertEquals(InstanceState.PRESENT, dao.findBySourceAndKey(1, "old")?.state)
        assertFalse(assertNotNull(dao.findBySourceAndKey(1, "new-0")).isAccessible)
        assertEquals(saved, database.sourceDao().getById(1)?.lastSyncAt)
        assertNull(database.sourceDao().getById(1)?.syncCursor)
        assertEquals("old", library.getPage(10, timeZone = TimeZone.UTC).groups.single().items.single().bestCopy.key)
    }
}
