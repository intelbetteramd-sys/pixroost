package app.pixroost.library.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.database.model.InstanceState
import app.pixroost.library.domain.model.LibraryCopyAvailability
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryQuery
import app.pixroost.sources.api.domain.MediaSource
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.MediaQuality
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import app.pixroost.database.model.SourceKind as DbSourceKind

class LibraryAccessibilityTest {
    private val fixture = LibraryFixture()
    private val library get() = fixture.library

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `reselecting gallery photos hides previous cards and regranting access keeps copy IDs`() = runTest {
        val gallery = fixture.connect(DbSourceKind.DEVICE_GALLERY)
        val a = fixture.media(gallery, "a").copy(sha256 = "ab".repeat(32))
        val b = fixture.media(gallery, "b")
        scanGallery(gallery, a)
        val previous = fixture.copy(gallery, "a").let { it.copy(hashedRevision = it.revision, verifiedAt = 101) }
        fixture.database.instanceDao().update(previous)

        scanGallery(gallery, b)
        val hidden = fixture.copy(gallery, "a")
        val bId = fixture.copy(gallery, "b").id
        assertEquals(listOf("b"), fixture.keys())
        assertEquals(1L, library.getTimeline(TimeZone.UTC).single().count)
        assertEquals(1L, library.getSources().single().itemCount)
        assertFalse(hidden.isAccessible)
        assertEquals(InstanceState.PRESENT, hidden.state)
        assertEquals(previous.id, hidden.id)
        assertEquals(previous.assetId, hidden.assetId)
        assertEquals(previous.hashedRevision, hidden.hashedRevision)
        assertEquals(previous.verifiedAt, hidden.verifiedAt)
        assertContentEquals(previous.sha256, hidden.sha256)

        fixture.reopen()
        assertEquals(listOf("b"), fixture.keys())
        scanGallery(gallery, a, b, coverage = InventoryCoverage.COMPLETE)
        val restored = fixture.copy(gallery, "a")
        assertEquals(setOf("a", "b"), fixture.keys().toSet())
        assertEquals(2L, library.getTimeline(TimeZone.UTC).single().count)
        assertEquals(previous.id, restored.id)
        assertEquals(previous.verifiedAt, restored.verifiedAt)
        assertTrue(restored.isAccessible)
        assertEquals(bId, fixture.copy(gallery, "b").id)
    }

    @Test
    fun `a hidden original still groups duplicates while the feed picks the accessible mirror`() = runTest {
        val gallery = fixture.connect(DbSourceKind.DEVICE_GALLERY)
        val cloud = fixture.connect(DbSourceKind.DROPBOX)
        val hash = "ab".repeat(32)
        val original = fixture.media(gallery, "original").copy(sha256 = hash, quality = MediaQuality.ORIGINAL)
        val mirror = fixture.media(cloud, "mirror").copy(sha256 = hash, quality = MediaQuality.REDUCED)
        scanGallery(gallery, original)
        scanGallery(gallery)
        val source = fixture.fake(
            cloud,
            null to listOf(fixture.batch(cloud, listOf(mirror))),
            kind = SourceKind.DROPBOX,
        )
        assertIs<AppResult.Success<Unit>>(library.synchronize(source))

        val hidden = fixture.copy(gallery, "original")
        assertEquals(hidden.assetId, fixture.copy(cloud, "mirror").assetId)
        assertEquals(hidden.id, assertNotNull(fixture.database.assetDao().getById(hidden.assetId)).bestInstanceId)
        val cloudOnly = LibraryQuery(LibraryFilter.CloudOnly)
        val item = library.getPage(20, timeZone = TimeZone.UTC, query = cloudOnly).groups.single().items.single()
        assertEquals(cloud, item.bestCopy.sourceId)
        assertEquals(listOf(cloud), item.locations.map { it.sourceId })
        assertEquals(listOf(0L, 1L), library.getSources().map { it.itemCount })
        assertEquals(emptyList(), library.getTimeline(TimeZone.UTC, LibraryQuery(LibraryFilter.AtSource(gallery))))
    }

    @Test
    fun `failed incomplete and cancelled full cycles leave the published selection intact`() = runTest {
        val gallery = fixture.connect(DbSourceKind.DEVICE_GALLERY)
        val a = fixture.media(gallery, "a")
        val b = fixture.media(gallery, "b")
        scanGallery(gallery, a)
        scanGallery(gallery, b)
        val c = fixture.media(gallery, "c")
        val page = fixture.batch(gallery, listOf(a, c), coverage = InventoryCoverage.ACCESSIBLE_ONLY)
        val incomplete = fixture.batch(
            gallery,
            listOf(a, c),
            cursor = SyncCursor(gallery, "incomplete"),
            complete = false,
            coverage = InventoryCoverage.ACCESSIBLE_ONLY,
        )
        val failure = AppResult.Failure(PermissionDeniedError())
        val scripts = listOf(listOf(incomplete, failure), listOf(incomplete))
        for (pages in scripts) {
            val source = fixture.fake(gallery, null to pages, kind = SourceKind.DEVICE_GALLERY)
            assertIs<AppResult.Failure>(library.synchronize(source))
            assertSelectionB(gallery)
        }

        val terminalApplied = CompletableDeferred<Unit>()
        val connector = object : MediaSource by fixture.fake(gallery, kind = SourceKind.DEVICE_GALLERY) {
            override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> = flow {
                emit(page)
                terminalApplied.complete(Unit)
                awaitCancellation()
            }
        }
        val scan = launch { library.synchronize(connector) }
        terminalApplied.await()
        assertSelectionB(gallery)
        scan.cancelAndJoin()
        fixture.reopen()
        assertSelectionB(gallery)

        fixture.execute(
            """
            CREATE TRIGGER reject_visibility_commit BEFORE UPDATE OF last_sync_at ON source
            BEGIN SELECT RAISE(ABORT, 'fixture rejection'); END
            """.trimIndent(),
        )
        val final = fixture.fake(gallery, null to listOf(page), kind = SourceKind.DEVICE_GALLERY)
        assertIs<AppResult.Failure>(library.synchronize(final))
        fixture.reopen()
        assertSelectionB(gallery)
        fixture.execute("DROP TRIGGER reject_visibility_commit")
        val hidden = fixture.copy(gallery, "c")
        scanGallery(gallery, c)
        assertEquals(listOf("c"), fixture.keys())
        assertEquals(hidden.id, fixture.copy(gallery, "c").id)
        assertEquals(InstanceState.PRESENT, fixture.copy(gallery, "b").state)
        assertEquals(c.ref, library.observeOriginal(hidden.assetId).first()?.ref)
    }

    @Test
    fun `a new revision of a visible photo waits for full publication`() = runTest {
        val gallery = fixture.connect(DbSourceKind.DEVICE_GALLERY)
        val first = fixture.media(gallery, "b")
        scanGallery(gallery, first)
        val before = fixture.copy(gallery, "b")
        val second = fixture.media(gallery, "b", revision = "r2")
        fixture.execute(
            """
            CREATE TRIGGER reject_revision BEFORE UPDATE OF last_sync_at ON source
            BEGIN SELECT RAISE(ABORT, 'fixture rejection'); END
            """.trimIndent(),
        )
        val page = fixture.batch(gallery, listOf(second), coverage = InventoryCoverage.ACCESSIBLE_ONLY)
        val broken = fixture.fake(gallery, null to listOf(page), kind = SourceKind.DEVICE_GALLERY)
        assertIs<AppResult.Failure>(library.synchronize(broken))
        fixture.reopen()
        fixture.execute("DROP TRIGGER reject_revision")
        assertEquals(before, fixture.copy(gallery, "b"))
        assertEquals(first.ref, library.observeOriginal(before.assetId).first()?.ref)
        scanGallery(gallery, second)
        val after = fixture.copy(gallery, "b")
        assertEquals(before.id, after.id)
        assertEquals(second.ref, library.observeOriginal(after.assetId).first()?.ref)
    }

    @Test
    fun `the last occurrence of a staged key wins even when it restores the prior revision`() = runTest {
        val source = fixture.connect()
        val first = fixture.media(source, "b")
        fixture.full(source, first)
        val before = fixture.copy(source, "b")
        val revised = fixture.media(source, "b", revision = "r2")
        val pages = listOf(
            fixture.batch(source, listOf(revised), SyncCursor(source, "partial"), complete = false),
            fixture.batch(source, listOf(first)),
        )
        assertIs<AppResult.Success<Unit>>(library.synchronize(fixture.fake(source, null to pages)))
        assertEquals(before, fixture.copy(source, "b"))
        assertEquals(first.ref, library.observeOriginal(before.assetId).first()?.ref)
    }

    @Test
    fun `a delta upsert restores accessibility only for the affected copy`() = runTest {
        val source = fixture.connect()
        val a = fixture.media(source, "a")
        val b = fixture.media(source, "b")
        val cursor = SyncCursor(source, "inventory")
        fixture.full(source, a, b)
        fixture.full(source, cursor = cursor)
        assertFalse(fixture.copy(source, "a").isAccessible)
        assertFalse(fixture.copy(source, "b").isAccessible)

        val page = fixture.batch(source, listOf(a), cursor = SyncCursor(source, "delta"), mode = SyncMode.DELTA)
        assertIs<AppResult.Success<Unit>>(library.synchronize(fixture.fake(source, cursor to listOf(page))))
        assertTrue(fixture.copy(source, "a").isAccessible)
        assertFalse(fixture.copy(source, "b").isAccessible)
        assertEquals(InstanceState.MISSING, fixture.copy(source, "b").state)
        assertEquals(listOf("a"), fixture.keys())
    }

    private suspend fun scanGallery(
        sourceId: Long,
        vararg items: SourceMedia,
        coverage: InventoryCoverage = InventoryCoverage.ACCESSIBLE_ONLY,
    ) {
        val page = fixture.batch(sourceId, items.toList(), coverage = coverage)
        val source = fixture.fake(sourceId, null to listOf(page), kind = SourceKind.DEVICE_GALLERY)
        assertIs<AppResult.Success<Unit>>(library.synchronize(source))
    }

    private suspend fun assertSelectionB(sourceId: Long) {
        assertEquals(listOf("b"), fixture.keys())
        val hidden = fixture.copy(sourceId, "c")
        assertFalse(hidden.isAccessible)
        assertEquals(1L, library.getTimeline(TimeZone.UTC).single().count)
        assertEquals(1L, library.getSources().single().itemCount)
        assertTrue(fixture.database.instanceIndexDao().getPresentLocations(listOf(hidden.assetId)).isEmpty())
        val details = assertNotNull(library.observeDetails(hidden.assetId).first())
        assertNull(details.previewItem)
        assertEquals(LibraryCopyAvailability.Inaccessible, details.copies.single().availability)
        assertNull(library.observeOriginal(hidden.assetId).first())
        assertFalse(fixture.copy(sourceId, "a").isAccessible)
        assertTrue(fixture.copy(sourceId, "b").isAccessible)
        assertEquals(InstanceState.PRESENT, fixture.copy(sourceId, "a").state)
    }
}
