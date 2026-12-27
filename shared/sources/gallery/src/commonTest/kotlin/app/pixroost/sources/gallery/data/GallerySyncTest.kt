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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class GallerySyncTest {
    @Test
    fun `a concurrent scan cannot forget a volume learned after it captured its starting state`() = runTest {
        val gateway = FakeMediaStoreGateway()
        val source = gateway.source(testScheduler)
        val stalled = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        var firstSnapshot = true
        gateway.beforeSnapshot = {
            if (firstSnapshot) {
                firstSnapshot = false
                stalled.complete(Unit)
                resume.await()
            }
        }
        val earlier = async { source.changes().single() }
        stalled.await()
        gateway.volumes = listOf(PRIMARY, SECONDARY)
        assertEquals(InventoryCoverage.COMPLETE, source.batch().coverage)
        gateway.volumes = listOf(PRIMARY)
        resume.complete(Unit)

        assertEquals(AppResult.Failure(StorageError()), earlier.await())
    }

    @Test
    fun `unmounting a known card cannot establish absence even after restarting a full inventory`() = runTest {
        val gateway = FakeMediaStoreGateway().apply { volumes = listOf(PRIMARY, SECONDARY) }
        val source = gateway.source(testScheduler)
        gateway.put("on-card", volume = SECONDARY)
        val cursor = assertNotNull(source.batch().nextCursor)
        gateway.volumes = listOf(PRIMARY)
        assertEquals(AppResult.Failure(InvalidCursorError()), source.changes(cursor).single())

        repeat(10) {
            val full = source.batch()
            assertEquals(SyncMode.FULL, full.mode)
            assertEquals(InventoryCoverage.ACCESSIBLE_ONLY, full.coverage)
            assertTrue(full.removed.isEmpty())
            assertNull(full.nextCursor)
        }
        gateway.volumes = listOf(PRIMARY, SECONDARY)
        assertEquals(InventoryCoverage.COMPLETE, source.batch().coverage)
    }

    @Test
    fun `new instances retain offline scopes supplied by the index or platform`() = runTest {
        val gateway = FakeMediaStoreGateway()
        val restored = gateway.source(testScheduler, knownVolumes = setOf(SECONDARY.name))
        assertEquals(InventoryCoverage.ACCESSIBLE_ONLY, restored.batch().coverage)

        gateway.unavailableVolumes = setOf(SECONDARY.name)
        val fresh = gateway.source(testScheduler)
        assertEquals(InventoryCoverage.ACCESSIBLE_ONLY, fresh.batch().coverage)
        gateway.unavailableVolumes = emptySet()
        assertEquals(InventoryCoverage.ACCESSIBLE_ONLY, fresh.batch().coverage)
    }

    @Test
    fun `full inventory and delta use separate watermarks per volume`() = runTest {
        val gateway = FakeMediaStoreGateway().apply { volumes = listOf(PRIMARY, SECONDARY) }
        val source = gateway.source(testScheduler)
        val original = gateway.put("updated")
        val deleted = gateway.put("deleted")
        val unchanged = gateway.put("unchanged", volume = SECONDARY)

        val full = source.batch()
        assertEquals(SyncMode.FULL, full.mode)
        assertEquals(InventoryCoverage.COMPLETE, full.coverage)
        assertTrue(full.isComplete)
        assertEquals(setOf(original, deleted, unchanged), full.upserts.toSet())
        assertTrue(full.removed.isEmpty())
        assertTrue(gateway.keyReads.isEmpty())

        val updated = gateway.put("updated", revision = "r2", generation = 11)
        val added = gateway.put("added", volume = SECONDARY, generation = 41)
        gateway.remove(deleted)
        gateway.volumes = listOf(SECONDARY.copy(generation = 41), PRIMARY.copy(generation = 11))
        gateway.reads.clear()

        val delta = source.batch(assertNotNull(full.nextCursor))
        assertEquals(SyncMode.DELTA, delta.mode)
        assertEquals(InventoryCoverage.COMPLETE, delta.coverage)
        assertTrue(delta.isComplete)
        assertEquals(setOf(updated, added), delta.upserts.toSet())
        assertEquals(listOf(deleted.ref), delta.removed)
        assertEquals(mapOf(PRIMARY.name to 10L, SECONDARY.name to 40L), gateway.reads.toMap())
        assertEquals(setOf(PRIMARY.name, SECONDARY.name), gateway.keyReads.toSet())

        gateway.remove(updated)
        gateway.reads.clear()
        val next = source.batch(assertNotNull(delta.nextCursor))
        assertTrue(next.upserts.isEmpty())
        assertEquals(listOf(updated.ref), next.removed)
        assertEquals(mapOf(PRIMARY.name to 11L, SECONDARY.name to 41L), gateway.reads.toMap())
    }

    @Test
    fun `legacy scan finds revised and backdated rows from a full metadata read`() = runTest {
        val gateway = FakeMediaStoreGateway().apply { volumes = listOf(PRIMARY.copy(generation = null)) }
        val source = gateway.source(testScheduler)
        val recent = Instant.parse("2026-05-01T00:00:00Z")
        gateway.put("updated", modifiedAt = recent)
        gateway.put("unchanged", modifiedAt = recent)
        val oldName = gateway.put("renamed", modifiedAt = recent, fileName = "before.jpg")
        val deleted = gateway.put("deleted")
        val cursor = assertNotNull(source.batch().nextCursor)

        val updated = gateway.put("updated", revision = "r2", modifiedAt = recent)
        val renamed = gateway.put("renamed", modifiedAt = recent, fileName = "after.jpg")
        val backdated = gateway.put("backdated", modifiedAt = Instant.parse("2020-01-01T00:00:00Z"))
        gateway.remove(deleted)

        val delta = source.batch(cursor)
        assertEquals(SyncMode.DELTA, delta.mode)
        assertEquals(oldName.ref, renamed.ref)
        assertEquals(setOf(updated, renamed, backdated), delta.upserts.toSet())
        assertEquals(listOf(deleted.ref), delta.removed)
        assertEquals(List<Pair<String, Long?>>(4) { PRIMARY.name to null }, gateway.reads)
        assertTrue(gateway.keyReads.isEmpty())
    }

    @Test
    fun `limited reads can be repeated after reselection and never issue cursors`() = runTest {
        val gateway = FakeMediaStoreGateway()
        val source = gateway.source(testScheduler)
        val first = gateway.put("first")
        val cursor = assertNotNull(source.batch().nextCursor)
        val limited = listOf(
            GalleryAccess(images = true, videos = false, selected = false),
            GalleryAccess(images = false, videos = true, selected = false),
            GalleryAccess(images = false, videos = false, selected = true),
        )
        for (access in limited) {
            gateway.access = access
            assertEquals(AppResult.Failure(InvalidCursorError()), source.changes(cursor).single())
            val partial = source.batch()
            assertEquals(SyncMode.FULL, partial.mode)
            assertEquals(InventoryCoverage.ACCESSIBLE_ONLY, partial.coverage)
            assertTrue(partial.isComplete)
            assertEquals(listOf(first), partial.upserts)
            assertTrue(partial.removed.isEmpty())
            assertNull(partial.nextCursor)
        }

        gateway.remove(first)
        val second = gateway.put("second")
        val reselected = source.batch()
        assertEquals(listOf(second), reselected.upserts)
        assertEquals(InventoryCoverage.ACCESSIBLE_ONLY, reselected.coverage)
        assertTrue(reselected.removed.isEmpty())
        assertNull(reselected.nextCursor)
        assertTrue(gateway.keyReads.isEmpty())
    }

    @Test
    fun `denied access prevents all inventory queries`() = runTest {
        val gateway = FakeMediaStoreGateway().apply { access = GalleryAccess(false, false, false) }
        val source = gateway.source(testScheduler)

        assertEquals(AppResult.Failure(PermissionDeniedError()), source.changes().single())
        assertTrue(gateway.reads.isEmpty())
        assertTrue(gateway.keyReads.isEmpty())
    }

    @Test
    fun `parallel collections from an old cursor are cold and independent`() = runTest {
        val gateway = FakeMediaStoreGateway()
        val source = gateway.source(testScheduler)
        val cursor = assertNotNull(source.batch().nextCursor)
        val flow = source.changes(cursor)
        assertEquals(1, gateway.reads.size)
        val added = gateway.put("added", generation = 11)
        gateway.volumes = listOf(PRIMARY.copy(generation = 11))

        val first = async { assertIs<AppResult.Success<ChangeBatch>>(flow.single()).value }
        val second = async { assertIs<AppResult.Success<ChangeBatch>>(flow.single()).value }
        val firstBatch = first.await()
        val secondBatch = second.await()
        assertEquals(listOf(added), firstBatch.upserts)
        assertEquals(firstBatch.copy(nextCursor = secondBatch.nextCursor), secondBatch)
        assertNotEquals(firstBatch.nextCursor, secondBatch.nextCursor)
        assertTrue(source.batch(assertNotNull(firstBatch.nextCursor)).upserts.isEmpty())
    }

    @Test
    fun `unknown foreign and evicted cursors require a new full scan`() = runTest {
        val gateway = FakeMediaStoreGateway()
        val source = gateway.source(testScheduler)
        val first = assertNotNull(source.batch().nextCursor)
        val invalid = AppResult.Failure(InvalidCursorError())
        assertEquals(invalid, gateway.source(testScheduler).changes(first).single())
        assertEquals(invalid, source.changes(first.copy(sourceId = first.sourceId + 1)).single())

        var latest = first
        repeat(ScanConstants.MAX_CHECKPOINTS) { latest = assertNotNull(source.batch().nextCursor) }
        assertEquals(invalid, source.changes(first).single())
        assertEquals(SyncMode.DELTA, source.batch(latest).mode)
    }

    private suspend fun GalleryMediaSource.batch(cursor: SyncCursor? = null): ChangeBatch =
        assertIs<AppResult.Success<ChangeBatch>>(changes(cursor).single()).value
}
