package app.pixroost.sources.folder.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.InvalidCursorError
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import java.nio.file.AccessDeniedException
import java.nio.file.NoSuchFileException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FolderMediaSourceTest {
    @Test
    fun `unsupported or placeholder entries cannot turn into confirmed removals`() = runTest {
        val files = FolderSourceFake()
        files.snapshot = FolderSnapshot("root-1", listOf(files.media("offline.jpg")))
        val source = files.source(testScheduler)
        val cursor = assertNotNull(source.batch().nextCursor)
        files.snapshot = FolderSnapshot("root-1", emptyList(), InventoryCoverage.ACCESSIBLE_ONLY)
        val limited = source.batch(cursor)
        assertEquals(SyncMode.FULL, limited.mode)
        assertEquals(InventoryCoverage.ACCESSIBLE_ONLY, limited.coverage)
        assertNull(limited.nextCursor)
        assertTrue(limited.removed.isEmpty())
    }

    @Test
    fun `an unsuccessful original open does not bind a new source to a temporary root`() = runTest {
        val files = FolderSourceFake().apply { snapshot = FolderSnapshot("temporary-root", emptyList()) }
        val source = files.source(testScheduler)
        files.beforeOpen = { throw NoSuchFileException(null) }
        assertEquals(AppResult.Failure(NotFoundError()), source.open(RemoteRef(1, "missing.jpg")))
        assertNull(source.attachedRootIdentity)
        files.beforeOpen = {}
        files.snapshot = FolderSnapshot("returned-original-root", emptyList())
        assertTrue(source.batch().isComplete)
        assertEquals("returned-original-root", source.attachedRootIdentity)
    }

    @Test
    fun `finite full and delta scans reconcile changes from independent checkpoints`() = runTest {
        val files = FolderSourceFake()
        val first = files.media("first")
        val removed = files.media("removed")
        files.snapshot = FolderSnapshot("root-1", listOf(first, removed))
        val source = files.source(testScheduler)
        val full = source.batch()
        assertEquals(SyncMode.FULL, full.mode)
        assertEquals(listOf(first, removed), full.upserts)
        val revised = files.media("first", "r2")
        val added = files.media("new")
        files.snapshot = FolderSnapshot("root-1", listOf(revised, added))
        val delta = source.batch(assertNotNull(full.nextCursor))
        assertEquals(SyncMode.DELTA, delta.mode)
        assertEquals(listOf(revised, added), delta.upserts)
        assertEquals(listOf(removed.ref), delta.removed)
        assertTrue(source.batch(assertNotNull(delta.nextCursor)).upserts.isEmpty())
        assertEquals(delta.upserts, source.batch(full.nextCursor).upserts)
        assertEquals("root-1", source.attachedRootIdentity)
    }

    @Test
    fun `unknown foreign expired and recreated cursors require a full scan`() = runTest {
        val files = FolderSourceFake()
        val source = files.source(testScheduler)
        val cursor = assertNotNull(source.batch().nextCursor)
        repeat(9) { source.batch() }
        val error = AppResult.Failure(InvalidCursorError())
        assertEquals(error, source.changes(cursor).single())
        assertEquals(error, source.changes(SyncCursor(2, "foreign")).single())
        assertEquals(error, source.changes(SyncCursor(1, "unknown")).single())
        assertEquals(error, files.source(testScheduler).changes(cursor).single())
    }

    @Test
    fun `missing and inaccessible folders fail without advancing the old checkpoint`() = runTest {
        val files = FolderSourceFake()
        val source = files.source(testScheduler)
        val cursor = assertNotNull(source.batch().nextCursor)
        files.beforeScan = { throw NoSuchFileException("fixture") }
        assertEquals(AppResult.Failure(NotFoundError()), source.changes(cursor).single())
        files.beforeScan = { throw AccessDeniedException("fixture") }
        assertEquals(AppResult.Failure(PermissionDeniedError()), source.changes(cursor).single())
        files.beforeScan = {}
        assertTrue(source.batch(cursor).isComplete)
    }

    @Test
    fun `replaced root cannot be silently accepted by restarting a full scan`() = runTest {
        val files = FolderSourceFake()
        val source = files.source(testScheduler)
        val cursor = assertNotNull(source.batch().nextCursor)
        files.snapshot = FolderSnapshot("different-volume-or-directory", emptyList())
        assertEquals(AppResult.Failure(InvalidCursorError()), source.changes(cursor).single())
        assertEquals(AppResult.Failure(StorageError()), source.changes().single())
        assertEquals(AppResult.Failure(StorageError()), source.open(RemoteRef(1, "same.jpg", "r1")))
        assertTrue(files.streams.isEmpty())
        assertEquals(AppResult.Failure(StorageError()), files.source(testScheduler, "root-1").changes().single())
    }

    @Test
    fun `unknown root identity keeps inventory and originals accessible while previews are unsupported`() = runTest {
        val files = FolderSourceFake().apply { snapshot = FolderSnapshot(null, emptyList()) }
        val source = files.source(testScheduler)
        val full = source.batch()
        assertEquals(InventoryCoverage.ACCESSIBLE_ONLY, full.coverage)
        assertNull(full.nextCursor)
        assertTrue(full.removed.isEmpty())
        val ref = RemoteRef(1, "image.jpg", "r1")
        val unsupported = AppResult.Failure(UnsupportedOperationError())
        assertEquals(unsupported, source.validatePreview(ref))
        assertEquals(unsupported, source.thumbnail(ref, 64))
        val stream = assertIs<AppResult.Success<*>>(source.open(ref)).value as FolderSourceFake.Stream
        stream.close()
        assertTrue(stream.closed)
        assertNull(source.attachedRootIdentity)
    }

    @Test
    fun `cancellation during inventory produces no successful empty result`() = runTest {
        val files = FolderSourceFake()
        val entered = CompletableDeferred<Unit>()
        files.beforeScan = {
            entered.complete(Unit)
            awaitCancellation()
        }
        var emitted = false
        val job = launch { files.source(testScheduler).changes().collect { emitted = true } }
        entered.await()
        job.cancelAndJoin()
        assertFalse(emitted)
    }

    @Test
    fun `original ownership is transferred only after dispatch back to an active caller`() = runTest {
        val files = FolderSourceFake()
        val source = files.source(testScheduler)
        val ref = RemoteRef(1, "first", "r1")
        val stream = assertIs<AppResult.Success<*>>(source.open(ref)).value as FolderSourceFake.Stream
        assertFalse(stream.closed)
        stream.close()
        assertTrue(stream.closed)
        assertEquals(AppResult.Failure(NotFoundError()), source.open(ref.copy(sourceId = 2)))
        lateinit var caller: Job
        files.beforeOpen = { launch { caller.cancel() } }
        caller = launch { source.open(ref) }
        caller.join()
        assertTrue(caller.isCancelled)
        assertTrue(files.streams.last().closed)
    }

    private suspend fun FolderMediaSource.batch(cursor: SyncCursor? = null): ChangeBatch =
        assertIs<AppResult.Success<ChangeBatch>>(changes(cursor).single()).value
}
