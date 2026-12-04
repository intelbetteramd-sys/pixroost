package app.pixroost.library.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.UnexpectedError
import app.pixroost.database.model.InstanceQuality
import app.pixroost.database.model.InstanceState
import app.pixroost.sources.api.domain.model.MediaQuality
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant
import app.pixroost.database.model.SourceKind as DbSourceKind

class LibraryIndexingTest {
    private val fixture = LibraryFixture()

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `two sources share a feed and replay keeps both IDs stable`() = runTest {
        val folder = fixture.connect()
        val gallery = fixture.connect(DbSourceKind.DEVICE_GALLERY)
        val photo = fixture.media(folder, "shared-key")
        val video = fixture.media(gallery, "shared-key", Instant.fromEpochMilliseconds(100))
            .copy(type = MediaType.VIDEO)

        fixture.full(folder, photo.copy(modifiedAt = fixture.now))
        val first = fixture.copy(folder, "shared-key")
        fixture.full(folder, photo.copy(modifiedAt = fixture.now))
        val gallerySource = fixture.fake(
            gallery,
            null to listOf(fixture.batch(gallery, listOf(video))),
            kind = SourceKind.DEVICE_GALLERY,
        )
        assertIs<AppResult.Success<Unit>>(fixture.library.synchronize(gallerySource))

        val replay = fixture.copy(folder, "shared-key")
        assertEquals(first.id, replay.id)
        assertEquals(first.assetId, replay.assetId)
        assertEquals(InstanceQuality.UNKNOWN, replay.quality)
        assertEquals(fixture.now.toEpochMilliseconds(), replay.lastSeenAt)
        assertNull(replay.inSharedFolder)
        assertNull(replay.sizeBytes)
        val items = fixture.page().groups.flatMap { it.items }
        assertEquals(listOf(MediaType.VIDEO, MediaType.PHOTO), items.map { it.type })
        assertEquals(listOf(gallery, folder), items.map { it.bestCopy.sourceId })
        assertNull(items.last().takenAt)
        assertNull(items.last().width)
        assertEquals(fixture.now.toEpochMilliseconds(), fixture.database.sourceDao().getById(folder)?.lastSyncAt)
    }

    @Test
    fun `reported hash groups copies and changed revision detaches only the changed copy`() = runTest {
        val firstSource = fixture.connect()
        val secondSource = fixture.connect()
        val date = Instant.fromEpochMilliseconds(200)
        val hash = "ab".repeat(32)
        val first = fixture.media(firstSource, "first", date).copy(sha256 = hash, quality = MediaQuality.ORIGINAL)
        val second = fixture.media(secondSource, "second", date).copy(sha256 = hash.uppercase())
        fixture.full(firstSource, first)
        fixture.full(secondSource, second)

        val before = fixture.copy(firstSource, "first")
        assertEquals(before.assetId, fixture.copy(secondSource, "second").assetId)
        assertEquals(listOf("first"), fixture.keys())
        assertNull(before.verifiedAt)
        assertNull(before.hashedRevision)
        fixture.database.instanceDao().update(before.copy(verifiedAt = 100, hashedRevision = before.revision))

        val changed = first.copy(ref = first.ref.copy(revision = "r2"), takenAt = fixture.now, sha256 = null)
        fixture.full(firstSource, changed)

        val after = fixture.copy(firstSource, "first")
        val survivor = fixture.copy(secondSource, "second")
        assertEquals(before.id, after.id)
        assertNotEquals(before.assetId, after.assetId)
        assertEquals(before.assetId, survivor.assetId)
        assertNull(after.sha256)
        assertNull(after.verifiedAt)
        assertNull(after.hashedRevision)
        val oldAsset = assertNotNull(fixture.database.assetDao().getById(survivor.assetId))
        assertEquals(survivor.id, oldAsset.bestInstanceId)
        assertEquals(date.toEpochMilliseconds(), oldAsset.takenAt)
        assertEquals(listOf("second", "first"), fixture.keys())
    }

    @Test
    fun `a new revision with the same reported SHA keeps the shared asset and clears verification`() = runTest {
        val firstSource = fixture.connect()
        val secondSource = fixture.connect()
        val hash = "ab".repeat(32)
        val first = fixture.media(firstSource, "first").copy(sha256 = hash, quality = MediaQuality.ORIGINAL)
        val second = fixture.media(secondSource, "second").copy(sha256 = hash)
        fixture.full(firstSource, first)
        fixture.full(secondSource, second)
        val original = fixture.copy(firstSource, "first")
        val mirror = fixture.copy(secondSource, "second")
        fixture.database.instanceDao().update(original.copy(verifiedAt = 100, hashedRevision = original.revision))

        fixture.full(
            firstSource,
            first.copy(ref = first.ref.copy(revision = "r2"), fileId = "new-identity"),
        )

        val updated = fixture.copy(firstSource, "first")
        assertEquals(original.id, updated.id)
        assertEquals(original.assetId, updated.assetId)
        assertEquals(original.assetId, fixture.copy(secondSource, "second").assetId)
        assertEquals(mirror.id, fixture.copy(secondSource, "second").id)
        assertEquals(original.id, fixture.database.assetDao().getById(original.assetId)?.bestInstanceId)
        assertEquals("r2", updated.revision)
        assertEquals("new-identity", updated.fileId)
        assertNull(updated.verifiedAt)
        assertNull(updated.hashedRevision)
        assertEquals(listOf("first"), fixture.keys())
    }

    @Test
    fun `a lone copy with the same reported SHA keeps its asset across revision changes`() = runTest {
        val source = fixture.connect()
        val media = fixture.media(source, "only").copy(sha256 = "ab".repeat(32))
        fixture.full(source, media)
        val before = fixture.copy(source, "only")
        fixture.database.instanceDao().update(before.copy(verifiedAt = 100, hashedRevision = before.revision))

        fixture.full(source, media.copy(ref = media.ref.copy(revision = "r2")))

        val after = fixture.copy(source, "only")
        assertEquals(before.id, after.id)
        assertEquals(before.assetId, after.assetId)
        assertNull(after.verifiedAt)
        assertNull(after.hashedRevision)
        assertEquals(listOf("only"), fixture.keys())
    }

    @Test
    fun `a different reported SHA detaches the revised copy from the shared asset`() = runTest {
        val source = fixture.connect()
        val mirrorSource = fixture.connect()
        val media = fixture.media(source, "first").copy(sha256 = "ab".repeat(32))
        fixture.full(source, media)
        fixture.full(mirrorSource, fixture.media(mirrorSource, "mirror").copy(sha256 = media.sha256))
        val before = fixture.copy(source, "first")

        fixture.full(source, media.copy(ref = media.ref.copy(revision = "r2"), sha256 = "cd".repeat(32)))

        val after = fixture.copy(source, "first")
        assertEquals(before.id, after.id)
        assertNotEquals(before.assetId, after.assetId)
        assertEquals(before.assetId, fixture.copy(mirrorSource, "mirror").assetId)
        assertEquals(2, fixture.keys().size)
        assertNull(after.verifiedAt)
        assertNull(after.hashedRevision)
    }

    @Test
    fun `a newly reported hash joins its matching asset without moving other copies`() = runTest {
        val firstSource = fixture.connect()
        val secondSource = fixture.connect()
        val thirdSource = fixture.connect()
        val first = fixture.media(firstSource, "first")
        val matching = fixture.media(secondSource, "match").copy(sha256 = "ab".repeat(32))
        val unrelated = fixture.media(thirdSource, "unrelated").copy(sha256 = "fe".repeat(32))
        fixture.full(firstSource, first)
        fixture.full(secondSource, matching)
        fixture.full(thirdSource, unrelated)
        val original = fixture.copy(firstSource, "first")
        val other = fixture.copy(thirdSource, "unrelated")
        fixture.database.instanceDao().update(other.copy(assetId = original.assetId))

        fixture.full(firstSource, first.copy(sha256 = matching.sha256))

        val moved = fixture.copy(firstSource, "first")
        assertEquals(original.id, moved.id)
        assertEquals(fixture.copy(secondSource, "match").assetId, moved.assetId)
        assertEquals(original.assetId, fixture.copy(thirdSource, "unrelated").assetId)
        assertEquals(other.id, fixture.database.assetDao().getById(original.assetId)?.bestInstanceId)
        assertEquals(2, fixture.keys().size)
        assertNull(moved.verifiedAt)
        assertNull(moved.hashedRevision)
    }

    @Test
    fun `full inventory reconciles both pages and delta removes only the named copy`() = runTest {
        val owner = fixture.connect()
        val mirror = fixture.connect()
        val hash = "cb".repeat(32)
        val one = fixture.media(owner, "one").copy(sha256 = hash, quality = MediaQuality.ORIGINAL)
        val two = fixture.media(owner, "two")
        val obsolete = fixture.media(owner, "obsolete")
        val duplicate = fixture.media(mirror, "mirror").copy(sha256 = hash)
        fixture.full(owner, one, two, obsolete)
        fixture.full(mirror, duplicate)
        val checkpoint = SyncCursor(owner, "delta-base")
        val multiPage = listOf(
            fixture.batch(owner, listOf(one), SyncCursor(owner, "partial"), complete = false),
            fixture.batch(owner, listOf(two), checkpoint),
        )
        assertIs<AppResult.Success<Unit>>(fixture.library.synchronize(fixture.fake(owner, null to multiPage)))
        assertEquals(InstanceState.PRESENT, fixture.copy(owner, "one").state)
        assertEquals(InstanceState.PRESENT, fixture.copy(owner, "two").state)
        assertEquals(InstanceState.MISSING, fixture.copy(owner, "obsolete").state)

        val next = SyncCursor(owner, "delta-next")
        val addition = fixture.media(owner, "addition")
        val delta = fixture.batch(owner, listOf(addition), next, mode = SyncMode.DELTA, removed = listOf(one.ref))
        assertIs<AppResult.Success<Unit>>(fixture.library.synchronize(fixture.fake(owner, checkpoint to listOf(delta))))

        assertEquals(InstanceState.MISSING, fixture.copy(owner, "one").state)
        assertEquals(InstanceState.PRESENT, fixture.copy(mirror, "mirror").state)
        val bestId = fixture.database.assetDao().getById(fixture.copy(owner, "one").assetId)?.bestInstanceId
        assertEquals(fixture.copy(mirror, "mirror").id, bestId)
        assertEquals(next.value, fixture.database.sourceDao().getById(owner)?.syncCursor)
        assertEquals(setOf("two", "mirror", "addition"), fixture.keys().toSet())
    }

    @Test
    fun `synchronization requires an existing source of the matching kind`() = runTest {
        val folder = fixture.connect()
        val missing = fixture.library.synchronize(fixture.fake(folder + 1))
        val wrongKind = fixture.library.synchronize(fixture.fake(folder, kind = SourceKind.DEVICE_GALLERY))

        assertIs<NotFoundError>(assertIs<AppResult.Failure>(missing).error)
        assertIs<UnexpectedError>(assertIs<AppResult.Failure>(wrongKind).error)
        assertEquals(emptyList(), fixture.keys())
    }
}
