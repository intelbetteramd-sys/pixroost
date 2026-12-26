package app.pixroost.library.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.database.model.InstanceState
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class LibraryReturningCopyTest {
    private val fixture = LibraryFixture()
    private val hash = "ab".repeat(32)

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `returning copy joins the existing photo after a failed full scan and a restart`() = runTest {
        val a = fixture.connect()
        val b = fixture.connect()
        val photo = fixture.media(a, "a").copy(sha256 = hash)
        fixture.full(a, photo)
        val before = fixture.copy(a, "a")
        fixture.full(a)
        assertEquals(InstanceState.MISSING, fixture.copy(a, "a").state)
        fixture.full(b, fixture.media(b, "b").copy(sha256 = hash))
        val other = fixture.copy(b, "b")
        assertNotEquals(before.assetId, other.assetId)
        fixture.database.instanceDao().update(other.copy(verifiedAt = 123, hashedRevision = other.revision))

        val page = fixture.batch(a, listOf(photo), SyncCursor(a, "partial"), complete = false)
        val failed = fixture.fake(a, null to listOf(page, AppResult.Failure(StorageError())))
        assertIs<AppResult.Failure>(fixture.library.synchronize(failed))
        fixture.reopen()
        assertEquals(listOf(b), fixture.page().groups.single().items.single().locations.map { it.sourceId })

        repeat(2) {
            fixture.full(a, photo)
            val item = fixture.page().groups.single().items.single()
            assertEquals(other.assetId, item.assetId)
            assertEquals(setOf(a, b), item.locations.map { it.sourceId }.toSet())
            val returned = fixture.copy(a, "a")
            assertEquals(before.id, returned.id)
            assertNull(returned.verifiedAt)
            assertNull(returned.hashedRevision)
            assertEquals(other.id, fixture.copy(b, "b").id)
            assertEquals(123L, fixture.copy(b, "b").verifiedAt)
        }
    }

    @Test
    fun `delta return can use its own verified revision without a new reported hash`() = runTest {
        val a = fixture.connect()
        val b = fixture.connect()
        val photo = fixture.media(a, "a").copy(sha256 = hash)
        fixture.full(a, photo)
        val original = fixture.copy(a, "a")
        fixture.database.instanceDao().update(original.copy(verifiedAt = 123, hashedRevision = original.revision))
        val cursor = SyncCursor(a, "missing")
        fixture.full(a, cursor = cursor)
        fixture.full(b, fixture.media(b, "b").copy(sha256 = hash))

        val page = fixture.batch(a, listOf(photo.copy(sha256 = null)), SyncCursor(a, "back"), mode = SyncMode.DELTA)
        assertIs<AppResult.Success<Unit>>(fixture.library.synchronize(fixture.fake(a, cursor to listOf(page))))
        val returned = fixture.copy(a, "a")
        assertEquals(fixture.copy(b, "b").assetId, returned.assetId)
        assertEquals(123L, returned.verifiedAt)
        assertEquals(original.revision, returned.hashedRevision)
        assertNull(fixture.copy(b, "b").verifiedAt)
    }

    @Test
    fun `a returning photo does not join a video with the same hash`() = runTest {
        val a = fixture.connect()
        val b = fixture.connect()
        val photo = fixture.media(a, "a").copy(sha256 = hash)
        fixture.full(a, photo)
        val original = fixture.copy(a, "a")
        fixture.full(a)
        fixture.full(b, fixture.media(b, "b").copy(sha256 = hash, type = MediaType.VIDEO))
        fixture.full(a, photo)
        assertEquals(original.assetId, fixture.copy(a, "a").assetId)
        assertNotEquals(original.assetId, fixture.copy(b, "b").assetId)
        assertEquals(2, fixture.keys().size)
    }
}
