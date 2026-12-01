package app.pixroost.sources.gallery.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.InvalidCursorError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.gallery.data.FakeMediaStoreGateway.Companion.PRIMARY
import app.pixroost.sources.gallery.data.FakeMediaStoreGateway.Companion.SECONDARY
import app.pixroost.sources.gallery.data.model.GalleryAccess
import app.pixroost.sources.gallery.data.model.GallerySnapshot
import app.pixroost.sources.gallery.data.model.GalleryVolume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GalleryScanFailureTest {
    @Test
    fun `version change volume loss and generation reset invalidate a cursor before reading`() = runTest {
        val gateway = FakeMediaStoreGateway().apply { volumes = listOf(PRIMARY, SECONDARY) }
        val source = gateway.source(testScheduler)
        val full = assertIs<AppResult.Success<ChangeBatch>>(source.changes().single()).value
        val cursor = assertNotNull(full.nextCursor)
        gateway.reads.clear()

        val incompatibleVolumes = listOf(
            listOf(PRIMARY.copy(version = "reset"), SECONDARY),
            listOf(PRIMARY),
            listOf(PRIMARY.copy(generation = 9), SECONDARY),
            listOf(PRIMARY.copy(generation = null), SECONDARY),
            listOf(PRIMARY, SECONDARY.copy(name = "replacement")),
        )
        for (volumes in incompatibleVolumes) {
            gateway.volumes = volumes
            assertEquals(AppResult.Failure(InvalidCursorError()), source.changes(cursor).single())
        }

        gateway.volumes = listOf(PRIMARY, SECONDARY)
        gateway.access = GalleryAccess(false, false, false)
        assertEquals(AppResult.Failure(InvalidCursorError()), source.changes(cursor).single())
        assertTrue(gateway.reads.isEmpty())
        assertTrue(gateway.keyReads.isEmpty())
    }

    @Test
    fun `access and volume changes during a scan give a storage failure`() = runTest {
        val gateway = FakeMediaStoreGateway()
        val source = gateway.source(testScheduler)
        val full = assertIs<AppResult.Success<ChangeBatch>>(source.changes().single()).value
        val cursor = assertNotNull(full.nextCursor)
        val changes = listOf<() -> Unit>(
            { gateway.access = GalleryAccess(false, false, true) },
            { gateway.volumes = listOf(PRIMARY, SECONDARY) },
            { gateway.volumes = listOf(PRIMARY.copy(version = "reset")) },
            { gateway.volumes = listOf(PRIMARY.copy(generation = 11)) },
        )
        for (change in changes) {
            gateway.afterRead = { change() }
            assertEquals(AppResult.Failure(StorageError()), source.changes(cursor).single())
            gateway.access = GalleryAccess(true, true, false)
            gateway.volumes = listOf(PRIMARY)
        }
    }

    @Test
    fun `key discovered after delta query fails the scan and retry returns its metadata`() = runTest {
        val gateway = FakeMediaStoreGateway()
        val source = gateway.source(testScheduler)
        val full = assertIs<AppResult.Success<ChangeBatch>>(source.changes().single()).value
        val cursor = assertNotNull(full.nextCursor)
        gateway.volumes = listOf(PRIMARY.copy(generation = 11))
        gateway.afterRead = { gateway.put("late", generation = 11) }

        assertEquals(AppResult.Failure(StorageError()), source.changes(cursor).single())

        gateway.afterRead = {}
        val delta = assertIs<AppResult.Success<ChangeBatch>>(source.changes(cursor).single()).value
        assertEquals("${PRIMARY.name}/late", delta.upserts.single().ref.key)
        assertTrue(delta.removed.isEmpty())
        assertNotNull(delta.nextCursor)
    }

    @Test
    fun `legacy scan detects removal during a read without a generation change`() = runTest {
        val gateway = FakeMediaStoreGateway().apply { volumes = listOf(PRIMARY.copy(generation = null)) }
        val source = gateway.source(testScheduler)
        val item = gateway.put("deleted")
        val full = assertIs<AppResult.Success<ChangeBatch>>(source.changes().single()).value
        val cursor = assertNotNull(full.nextCursor)
        gateway.afterRead = { gateway.remove(item) }

        assertEquals(AppResult.Failure(StorageError()), source.changes(cursor).single())

        gateway.afterRead = {}
        val delta = assertIs<AppResult.Success<ChangeBatch>>(source.changes(cursor).single()).value
        assertEquals(listOf(item.ref), delta.removed)
        assertTrue(delta.upserts.isEmpty())
    }

    @Test
    fun `negative provider generations fail before reading metadata`() = runTest {
        val gateway = FakeMediaStoreGateway().apply { volumes = listOf(PRIMARY.copy(generation = -1)) }
        val source = gateway.source(testScheduler)

        assertEquals(AppResult.Failure(StorageError()), source.changes().single())
        assertTrue(gateway.reads.isEmpty())
    }

    @Test
    fun `failed queries do not emit an authoritative empty inventory`() = runTest {
        val gateway = FakeMediaStoreGateway()
        val source = gateway.source(testScheduler)
        gateway.afterRead = { error("Provider returned a null result") }
        assertEquals(AppResult.Failure(StorageError()), source.changes().single())

        gateway.afterRead = { throw GalleryAccessException() }
        assertEquals(AppResult.Failure(PermissionDeniedError()), source.changes().single())
    }

    @Test
    fun `cancelling a collection during an empty read emits nothing`() = runTest {
        val gateway = FakeMediaStoreGateway()
        val source = gateway.source(testScheduler)
        val reading = CompletableDeferred<Unit>()
        gateway.afterRead = {
            reading.complete(Unit)
            awaitCancellation()
        }

        val results = mutableListOf<AppResult<ChangeBatch>>()
        val collection = launch { source.changes().collect { results.add(it) } }
        reading.await()
        collection.cancelAndJoin()

        assertTrue(results.isEmpty())
    }

    @Test
    fun `snapshot and volume diagnostics redact provider identifiers`() {
        val volume = GalleryVolume("private-volume-uuid", "private-version", 1)
        val snapshot = GallerySnapshot(GalleryAccess(true, true, false), listOf(volume))
        for (description in listOf(volume.toString(), snapshot.toString())) {
            assertFalse(description.contains(volume.name))
            assertFalse(description.contains(volume.version))
        }
    }
}
