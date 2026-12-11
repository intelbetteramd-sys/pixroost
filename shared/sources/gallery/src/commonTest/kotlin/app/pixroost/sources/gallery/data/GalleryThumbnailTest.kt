package app.pixroost.sources.gallery.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.sources.gallery.data.model.GalleryAccess
import app.pixroost.sources.previews.domain.PreviewConstants
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GalleryThumbnailTest {
    @Test
    fun `unpinned references resolve to the current item before the bounded thumbnail request`() = runTest {
        val gateway = FakeMediaStoreGateway()
        val source = gateway.source(testScheduler)
        val current = gateway.put("photo").ref
        val unpinned = current.copy(revision = null)
        assertEquals(AppResult.Success(current), source.validatePreview(unpinned))
        val preview = assertIs<AppResult.Success<ByteArray>>(source.thumbnail(unpinned, Int.MAX_VALUE))
        assertContentEquals(byteArrayOf(1), preview.value)
        assertEquals(listOf(current to PreviewConstants.MAX_SIDE_PX), gateway.thumbnails)
        assertTrue(gateway.opened.isEmpty())
    }

    @Test
    fun `foreign and stale references fail before thumbnail generation`() = runTest {
        val gateway = FakeMediaStoreGateway()
        val source = gateway.source(testScheduler)
        val ref = gateway.put("photo").ref
        val missing = AppResult.Failure(NotFoundError())
        assertEquals(missing, source.thumbnail(ref.copy(sourceId = ref.sourceId + 1), 32))
        assertEquals(missing, source.thumbnail(ref.copy(revision = "stale"), 32))
        assertTrue(gateway.thumbnails.isEmpty())
    }

    @Test
    fun `revision change and access loss during generation discard the result`() = runTest {
        val gateway = FakeMediaStoreGateway()
        val source = gateway.source(testScheduler)
        val ref = gateway.put("photo").ref
        gateway.beforeThumbnail = { gateway.put("photo", revision = "r2") }
        assertEquals(AppResult.Failure(NotFoundError()), source.thumbnail(ref, 32))
        gateway.beforeThumbnail = { gateway.access = GalleryAccess(false, false, false) }
        val fresh = ref.copy(revision = "r2")
        val denied = AppResult.Failure(PermissionDeniedError())
        assertEquals(denied, source.thumbnail(fresh, 32))
        assertEquals(denied, source.validatePreview(fresh))
    }

    @Test
    fun `cancellation interrupts thumbnail work without returning a result`() = runTest {
        val gateway = FakeMediaStoreGateway()
        val source = gateway.source(testScheduler)
        val ref = gateway.put("photo").ref
        val started = CompletableDeferred<Unit>()
        gateway.beforeThumbnail = {
            started.complete(Unit)
            awaitCancellation()
        }
        var returned = false
        val job = launch {
            source.thumbnail(ref, 32)
            returned = true
        }
        started.await()
        job.cancelAndJoin()
        assertTrue(job.isCancelled && !returned)
    }
}
