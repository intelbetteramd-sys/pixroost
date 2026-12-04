package app.pixroost.library.data

import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.model.InstanceState
import app.pixroost.database.model.MediaType
import app.pixroost.database.model.SourceStatus
import app.pixroost.sources.api.domain.model.MediaQuality
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

class LibraryFeedTest {
    private val fixture = LibraryFixture()

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `keyset crosses equal and unknown dates while a newer item is inserted`() = runTest {
        val source = fixture.connect()
        val date = Instant.parse("2026-03-01T04:00:00Z")
        val tied = List(3) { fixture.media(source, "dated-$it", date) }
        val unknown = List(3) { fixture.media(source, "unknown-$it").copy(modifiedAt = date) }
        val originals = tied + unknown
        fixture.full(source, *originals.toTypedArray())
        val first = fixture.page(size = 2)
        val inserted = fixture.media(source, "new", Instant.parse("2026-03-02T04:00:00Z"))
        fixture.full(source, *(originals + inserted).toTypedArray())
        val second = fixture.page(size = 2, cursor = assertNotNull(first.nextCursor))
        val third = fixture.page(size = 2, cursor = assertNotNull(second.nextCursor))

        assertEquals(first.groups.single().date, second.groups.first().date)
        assertNull(second.groups.last().date)
        assertNull(second.nextCursor.takenAt)
        assertNull(third.groups.single().date)
        assertNull(third.nextCursor)
        val seen = (first.groups + second.groups + third.groups).flatMap { day -> day.items.map { it.bestCopy.key } }
        assertEquals((tied.reversed() + unknown.reversed()).map { it.ref.key }, seen)
        assertEquals("new", fixture.keys().first())
    }

    @Test
    fun `a page continues through equal dates earlier dates and unknown dates`() = runTest {
        val source = fixture.connect()
        val tied = List(2) { fixture.media(source, "tied-$it", Instant.fromEpochMilliseconds(100)) }
        val earlier = List(2) { fixture.media(source, "earlier-$it", Instant.fromEpochMilliseconds(50)) }
        val undated = List(2) { fixture.media(source, "unknown-$it") }
        fixture.full(source, *(tied + earlier + undated).toTypedArray())

        val first = fixture.page(size = 1)
        val second = fixture.page(size = 3, cursor = assertNotNull(first.nextCursor))
        val third = fixture.page(size = 3, cursor = assertNotNull(second.nextCursor))

        val items = (first.groups + second.groups + third.groups).flatMap { it.items }
        assertEquals(
            (tied.reversed() + earlier.reversed() + undated.reversed()).map { it.ref.key },
            items.map { it.bestCopy.key },
        )
        assertNull(third.nextCursor)
    }

    @Test
    fun `missing trashed orphaned and disabled copies cannot make a card visible`() = runTest {
        val disabled = fixture.connect()
        val other = fixture.connect()
        val sha = "01".repeat(32)
        val original = fixture.media(disabled, "original").copy(sha256 = sha, quality = MediaQuality.ORIGINAL)
        val shared = fixture.media(other, "survivor").copy(sha256 = sha, quality = MediaQuality.REDUCED)
        val hidden = fixture.media(disabled, "disabled-only")
        val missing = fixture.media(other, "missing")
        val trashed = fixture.media(other, "trashed")
        fixture.full(disabled, original, hidden)
        fixture.full(other, shared, missing, trashed)
        val db = fixture.database
        val sharedAssetId = fixture.copy(other, "survivor").assetId
        db.assetDao().insert(AssetEntity(mediaType = MediaType.PHOTO))
        db.instanceDao().update(fixture.copy(other, "missing").copy(state = InstanceState.MISSING))
        db.instanceDao().update(fixture.copy(other, "trashed").copy(state = InstanceState.TRASHED))
        val disabledRow = assertNotNull(db.sourceDao().getById(disabled)).copy(status = SourceStatus.DISABLED)

        db.sourceDao().update(disabledRow)
        assertEquals(listOf("survivor"), fixture.keys())
        db.sourceDao().delete(disabledRow)
        assertEquals(listOf("survivor"), fixture.keys())
        db.sourceDao().delete(assertNotNull(db.sourceDao().getById(other)))
        assertEquals(emptyList(), fixture.keys())
        assertNotNull(db.assetDao().getById(sharedAssetId))
    }

    @Test
    fun `invalidation detects source changes with a stable row count`() = runTest {
        val source = fixture.connect()
        fixture.full(source, fixture.media(source, "item"))
        val started = CompletableDeferred<Unit>()
        val invalidations = async {
            fixture.library.observeInvalidation().take(2).onEach { started.complete(Unit) }.toList()
        }
        started.await()

        val dao = fixture.database.sourceDao()
        dao.update(assertNotNull(dao.getById(source)).copy(status = SourceStatus.DISABLED))

        assertEquals(2, invalidations.await().size)
        assertEquals(emptyList(), fixture.keys())
    }
}
