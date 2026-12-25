package app.pixroost.library.data

import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.entity.InstanceEntity
import app.pixroost.database.model.InstanceQuality
import app.pixroost.database.model.InstanceState
import app.pixroost.database.model.MediaType
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryPhotoNeighbours
import app.pixroost.library.domain.model.LibraryQuery
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Instant

class LibraryPhotoNeighboursTest {
    private val fixture = LibraryFixture()
    private val database get() = fixture.database

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `one item pages skip moving media across ties and the undated boundary without wrapping`() = runTest {
        val source = fixture.connect()
        val last = add(source, null)
        assertEquals(LibraryPhotoNeighbours(null, null), neighbours(last))
        add(source, null, MediaType.VIDEO)
        val firstUndated = add(source, null)
        add(source, null, MediaType.LIVE_PHOTO)
        val oldest = add(source, -1)
        add(source, 0, MediaType.VIDEO)
        val second = add(source, 1)
        add(source, 1, MediaType.VIDEO)
        val first = add(source, 1)
        val order = listOf(first, second, oldest, firstUndated, last)
        val cursor = assertNotNull(fixture.page(1).nextCursor)
        assertEquals(first, cursor)
        for ((index, position) in order.withIndex()) {
            val result = neighbours(position)
            assertEquals(order.getOrNull(index - 1)?.assetId, result.previous?.assetId)
            assertEquals(order.getOrNull(index + 1)?.assetId, result.next?.assetId)
        }
    }

    @Test
    fun `selection applies to both sides and source preference keeps all locations`() = runTest {
        val folder = fixture.connect()
        val cloud = fixture.connect(SourceKind.DROPBOX)
        val gallery = fixture.connect(SourceKind.DEVICE_GALLERY)
        val newer = add(cloud, 5)
        val shared = add(folder, 4)
        addCopy(shared.assetId, cloud, InstanceQuality.REDUCED)
        val selected = add(cloud, 3)
        val local = add(gallery, 2)
        val older = add(cloud, 1)

        val all = neighbours(selected)
        assertEquals(folder, all.previous?.bestCopy?.sourceId)
        assertEquals(local.assetId, all.next?.assetId)
        val atCloud = neighbours(selected, LibraryFilter.AtSource(cloud))
        val previous = assertNotNull(atCloud.previous)
        assertEquals(shared.assetId, previous.assetId)
        assertEquals(cloud, previous.bestCopy.sourceId)
        assertEquals(listOf(folder, cloud), previous.locations.map { it.sourceId })
        assertEquals(older.assetId, atCloud.next?.assetId)
        val cloudOnly = neighbours(selected, LibraryFilter.CloudOnly)
        assertEquals(newer.assetId, cloudOnly.previous?.assetId)
        assertEquals(atCloud.next, cloudOnly.next)
        assertEquals(
            LibraryPhotoNeighbours(cloudOnly.previous, all.next),
            neighbours(selected, LibraryFilter.NotOnComputer),
        )
        assertEquals(LibraryPhotoNeighbours(null, null), neighbours(selected, LibraryFilter.Videos))
    }

    @Test
    fun `observation follows date changes including null and refreshes copies and visibility`() = runTest {
        val source = fixture.connect()
        val other = fixture.connect()
        val newer = add(source, 3)
        val selected = add(source, 2)
        val older = add(other, 1)
        val updates = Channel<LibraryPhotoNeighbours>(Channel.UNLIMITED)
        backgroundScope.launch {
            fixture.library.observePhotoNeighbours(selected, LibraryQuery()).collect { updates.send(it) }
        }
        val initial = updates.receive()
        assertEquals(newer.assetId, initial.previous?.assetId)
        assertEquals(older.assetId, initial.next?.assetId)
        val row = assertNotNull(database.assetDao().getById(selected.assetId))
        database.assetDao().update(row.copy(takenAt = null))
        assertEquals(LibraryPhotoNeighbours(initial.next, null), updates.receive())
        database.assetDao().update(row.copy(takenAt = 4))
        assertEquals(LibraryPhotoNeighbours(null, initial.previous), updates.receive())
        val copy = fixture.copy(source, "asset-${newer.assetId}")
        database.instanceDao().update(copy.copy(revision = "r2"))
        assertEquals("r2", updates.receive().next?.bestCopy?.revision)
        database.instanceIndexDao().setAccessibility(listOf(copy.id), accessible = false)
        assertEquals(LibraryPhotoNeighbours(null, initial.next), updates.receive())
        val otherRow = assertNotNull(database.sourceDao().getById(other))
        database.sourceDao().update(otherRow.copy(status = SourceStatus.DISABLED))
        assertEquals(LibraryPhotoNeighbours(null, null), updates.receive())
    }

    @Test
    fun `deleted asset leaves a gap at the saved position even among identical dates`() = runTest {
        val source = fixture.connect()
        val older = add(source, 1)
        val selected = add(source, 1)
        val newer = add(source, 1)
        fixture.execute("DELETE FROM instance WHERE asset_id = ${selected.assetId}")
        fixture.execute("DELETE FROM asset WHERE id = ${selected.assetId}")
        val result = neighbours(selected)
        assertEquals(newer.assetId, result.previous?.assetId)
        assertEquals(older.assetId, result.next?.assetId)
    }

    private suspend fun neighbours(cursor: LibraryCursor, filter: LibraryFilter = LibraryFilter.All) =
        fixture.library.observePhotoNeighbours(cursor, LibraryQuery(filter)).first()

    private suspend fun add(source: Long, date: Long?, type: MediaType = MediaType.PHOTO): LibraryCursor {
        val id = database.assetDao().insert(AssetEntity(mediaType = type, takenAt = date))
        addCopy(id, source, InstanceQuality.ORIGINAL)
        return LibraryCursor(date?.let(Instant::fromEpochMilliseconds), id)
    }

    private suspend fun addCopy(asset: Long, source: Long, quality: InstanceQuality) {
        database.instanceDao().insert(
            InstanceEntity(
                assetId = asset,
                sourceId = source,
                remoteKey = "asset-$asset",
                quality = quality,
                revision = "r1",
                state = InstanceState.PRESENT,
                lastSeenAt = 0,
            ),
        )
    }
}
