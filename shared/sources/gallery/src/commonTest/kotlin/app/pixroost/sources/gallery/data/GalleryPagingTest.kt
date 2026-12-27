package app.pixroost.sources.gallery.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.InvalidCursorError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.sources.api.data.ScanConstants
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import app.pixroost.sources.gallery.data.FakeMediaStoreGateway.Companion.PRIMARY
import app.pixroost.sources.gallery.data.FakeMediaStoreGateway.Companion.SECONDARY
import app.pixroost.sources.gallery.data.model.GalleryAccess
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GalleryPagingTest {
    @Test
    fun `cancelled pages cannot resume and retry preserves ordering and removals`() = runTest {
        val fake = FakeMediaStoreGateway()
        val source = fake.source(testScheduler)
        val count = ScanConstants.PAGE_SIZE + 1
        val initial = List(count) { fake.put("old-$it") }
        val interrupted = source.pages().first()
        assertFalse(interrupted.isComplete)
        source.reject(assertNotNull(interrupted.nextCursor))
        val full = source.pages().toList()
        assertEquals(listOf(ScanConstants.PAGE_SIZE, 1), full.map { it.upserts.size })
        assertEquals(initial, full.flatMap { it.upserts })
        assertTrue(full.last().isComplete)
        val cursor = assertNotNull(full.last().nextCursor)
        fake.source(testScheduler).reject(cursor)

        initial.forEach { fake.remove(it) }
        val added = List(count) { fake.put("new-$it", generation = 11) }
        fake.volumes = listOf(PRIMARY.copy(generation = 11))
        source.reject(assertNotNull(source.pages(cursor).first().nextCursor))
        val delta = source.pages(cursor).toList()
        assertEquals(added, delta.flatMap { it.upserts })
        assertEquals(initial.map { it.ref }, delta.flatMap { it.removed })
        assertTrue(delta.all { it.mode == SyncMode.DELTA })
        assertTrue(delta.all { it.upserts.size + it.removed.size <= ScanConstants.PAGE_SIZE })
        assertTrue(delta.dropLast(1).none { it.isComplete })
        assertTrue(delta.last().isComplete)
        val empty = source.pages(assertNotNull(delta.last().nextCursor)).single()
        assertTrue(empty.isComplete && empty.upserts.isEmpty() && empty.removed.isEmpty())
    }

    @Test
    fun `access change while earlier pages are written rejects the final page`() = runTest {
        val fake = FakeMediaStoreGateway()
        repeat(ScanConstants.PAGE_SIZE + 1) { fake.put("$it") }
        val results = mutableListOf<AppResult<ChangeBatch>>()
        fake.source(testScheduler).changes().collect {
            results.add(it)
            fake.access = GalleryAccess(images = false, videos = false, selected = false)
        }
        assertEquals(2, results.size)
        assertEquals(AppResult.Failure(PermissionDeniedError()), results.last())
    }

    @Test
    fun `partial pages never confirm absence or publish a checkpoint`() = runTest {
        val fake = FakeMediaStoreGateway()
        repeat(ScanConstants.PAGE_SIZE + 1) { fake.put("$it") }
        fake.access = GalleryAccess(images = true, videos = false, selected = true)
        val source = fake.source(testScheduler)
        val pages = source.pages().toList()
        assertTrue(pages.size > 1)
        assertTrue(pages.all { it.coverage == InventoryCoverage.ACCESSIBLE_ONLY && it.removed.isEmpty() })
        source.reject(assertNotNull(pages.first().nextCursor))
        assertTrue(pages.last().isComplete)
        assertNull(pages.last().nextCursor)
    }

    @Test
    fun `item budget evicts old cursors and oversized scans repeat as full`() = runTest {
        val fake = FakeMediaStoreGateway()
        val source = fake.source(testScheduler)
        val size = ScanConstants.MAX_ITEMS / 2 + 1
        repeat(size) { fake.put("$it") }
        val old = assertNotNull(source.pages().last().nextCursor)
        source.pages().first()
        val current = assertNotNull(source.pages(old).single().nextCursor)
        source.reject(old)
        for (index in size..ScanConstants.MAX_ITEMS) fake.put("$index", generation = 11)
        fake.volumes = listOf(PRIMARY.copy(generation = 11))
        val large = source.pages(current).last()
        assertTrue(large.isComplete)
        assertNull(large.nextCursor)
        val retry = source.pages(large.nextCursor).last()
        assertEquals(SyncMode.FULL, retry.mode)
        assertTrue(retry.isComplete)
        assertNull(retry.nextCursor)
    }

    @Test
    fun `concurrent volume discovery rejects the final page`() = runTest {
        val fake = FakeMediaStoreGateway()
        repeat(ScanConstants.PAGE_SIZE + 1) { fake.put("$it") }
        val source = fake.source(testScheduler)
        val results = mutableListOf<AppResult<ChangeBatch>>()
        source.changes().collect { result ->
            results.add(result)
            if (results.size == 1) {
                fake.volumes = listOf(PRIMARY, SECONDARY)
                source.pages().last()
            }
        }
        assertEquals(2, results.size)
        assertEquals(AppResult.Failure(StorageError()), results.last())
    }

    private fun GalleryMediaSource.pages(cursor: SyncCursor? = null) =
        changes(cursor).map { assertIs<AppResult.Success<ChangeBatch>>(it).value }

    private suspend fun GalleryMediaSource.reject(cursor: SyncCursor) {
        assertEquals(AppResult.Failure(InvalidCursorError()), changes(cursor).single())
    }
}
