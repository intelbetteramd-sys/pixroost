package app.pixroost.library.data

import androidx.room3.useReaderConnection
import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.entity.InstanceEntity
import app.pixroost.database.model.InstanceQuality
import app.pixroost.database.model.InstanceState
import app.pixroost.database.model.MediaType
import app.pixroost.database.model.SourceKind
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryQuery
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LibraryPreviousPageTest {
    private val fixture = LibraryFixture()
    private val library get() = fixture.library
    private val utc = TimeZone.UTC

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `every filtered boundary returns the nearest newer items in feed order`() = runTest {
        val cloud = fixture.connect(SourceKind.YANDEX_DISK)
        val gallery = fixture.connect(SourceKind.DEVICE_GALLERY)
        val folder = fixture.connect()
        for (date in listOf(null, 0L, -1L, null, 0L, null, 0L)) {
            insert(cloud, date, MediaType.VIDEO)
            insert(folder, date, MediaType.PHOTO)
            insert(gallery, date, MediaType.PHOTO)
        }
        val filters = listOf(
            LibraryFilter.All,
            LibraryFilter.CloudOnly,
            LibraryFilter.NotOnComputer,
            LibraryFilter.Videos,
            LibraryFilter.AtSource(folder),
        )
        for (filter in filters) checkBoundaries(LibraryQuery(filter))
    }

    private suspend fun checkBoundaries(query: LibraryQuery) {
        val all = library.getPage(50, timeZone = utc, query = query).groups.flatMap { it.items }
        val positions = all.map { LibraryCursor(it.takenAt, it.assetId) }
        assertTrue(positions.size > 2)
        for ((index, before) in positions.withIndex()) {
            val page = library.getPreviousPage(2, before, utc, query)
            val context = "$query before $before"
            assertEquals(all.take(index).takeLast(2), page.groups.flatMap { it.items }, context)
            assertEquals(if (index > 2) positions[index - 2] else null, page.nextCursor, context)
        }
    }

    @Test
    fun `snapshot shares counts only for the same filter and zone`() = runTest {
        val cloud = fixture.connect(SourceKind.YANDEX_DISK)
        insert(cloud, -1L, MediaType.PHOTO)
        insert(cloud, 0L, MediaType.VIDEO)
        insert(cloud, null, MediaType.VIDEO)
        insert(cloud, null, MediaType.PHOTO)
        val view = library.feed.forVersion()
        val all = LibraryQuery()
        val videos = LibraryQuery(LibraryFilter.Videos)
        view.readSnapshot {
            assertTrue(fixture.database.useReaderConnection { it.inTransaction() })
            val undated = view.getTimeline(utc, all).last()
            assertEquals(2L, undated.count)
            val previous = view.getPreviousPage(1, undated.anchorCursor, utc, all)
            assertEquals(1L, previous.groups.single().totalCount)
            val shifted = view.getPage(1, null, TimeZone.of("UTC+01:00"), all)
            assertEquals(2L, shifted.groups.single().totalCount)
            assertEquals(2L, view.seekMonth(null, 1, utc, all).groups.single().totalCount)
            assertEquals(1L, view.seekMonth(null, 1, utc, videos).groups.single().totalCount)
        }
    }

    @Test
    fun `new versions and uncached reads see newly inserted items`() = runTest {
        val source = fixture.connect()
        val query = LibraryQuery()
        insert(source, null, MediaType.PHOTO)
        val view = library.feed.forVersion()
        assertEquals(1L, view.getTimeline(utc, query).single().count)
        assertEquals(1L, library.getTimeline(utc).single().count)
        insert(source, null, MediaType.VIDEO)
        assertEquals(2L, library.getTimeline(utc).single().count)
        assertEquals(2L, view.forVersion().getPage(1, null, utc, query).groups.single().totalCount)
    }

    private suspend fun insert(sourceId: Long, date: Long?, type: MediaType) {
        val id = fixture.database.assetDao().insert(AssetEntity(mediaType = type, takenAt = date))
        fixture.database.instanceDao().insert(
            InstanceEntity(
                assetId = id,
                sourceId = sourceId,
                remoteKey = "asset-$id",
                quality = InstanceQuality.UNKNOWN,
                state = InstanceState.PRESENT,
                lastSeenAt = 0,
            ),
        )
    }
}
