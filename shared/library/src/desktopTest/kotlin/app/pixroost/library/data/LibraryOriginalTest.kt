package app.pixroost.library.data

import app.pixroost.core.result.AppResult
import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.entity.InstanceEntity
import app.pixroost.database.model.InstanceQuality
import app.pixroost.database.model.InstanceState
import app.pixroost.database.model.MediaType
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus
import app.pixroost.library.domain.model.LibraryOriginal
import app.pixroost.sources.api.domain.model.MediaQuality
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import app.pixroost.sources.api.domain.model.MediaType as SourceMediaType
import app.pixroost.sources.api.domain.model.SourceKind as ConnectorKind

class LibraryOriginalTest {
    private val fixture = LibraryFixture()
    private val database get() = fixture.database

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `both local sources index viewable photos without upgrading quality`() = runTest {
        val refs = listOf(SourceKind.LOCAL_FOLDER, SourceKind.DEVICE_GALLERY).map { kind ->
            val id = fixture.connect(kind)
            val photo = fixture.media(id, "photo")
            val page = fixture.batch(id, listOf(photo))
            val source = fixture.fake(id, null to listOf(page), kind = ConnectorKind.valueOf(kind.name))
            assertIs<AppResult.Success<Unit>>(fixture.library.synchronize(source))
            photo.ref
        }
        val items = fixture.page().groups.flatMap { it.items }
        assertEquals(refs.toSet(), items.map { it.bestCopy }.toSet())
        for (item in items) {
            val candidate = assertNotNull(fixture.library.observeOriginal(item.assetId).first())
            assertEquals(item.bestCopy, candidate.ref)
            assertEquals(InstanceQuality.UNKNOWN, fixture.copy(candidate.ref.sourceId, candidate.ref.key).quality)
        }
    }

    @Test
    fun `existing v3 unknown local rows open without a rescan or a quality rewrite`() = runTest {
        // Seed the persisted v3 representation independently of the current indexing and quality mappings.
        val expected = listOf(SourceKind.LOCAL_FOLDER, SourceKind.DEVICE_GALLERY).map { kind ->
            val source = fixture.connect(kind)
            val asset = database.assetDao().insert(AssetEntity(mediaType = MediaType.PHOTO))
            fixture.execute(
                """
                INSERT INTO instance(asset_id, source_id, remote_key, quality, revision, state, last_seen_at)
                VALUES ($asset, $source, 'photo', 'UNKNOWN', 'legacy', 'PRESENT', 1)
                """.trimIndent(),
            )
            asset to RemoteRef(source, "photo", "legacy")
        }
        fixture.reopen()
        for ((asset, ref) in expected) {
            assertEquals(ref, fixture.library.observeOriginal(asset).first()?.ref)
            val stored = fixture.copy(ref.sourceId, ref.key)
            assertEquals(InstanceQuality.UNKNOWN, stored.quality)
            assertNull(stored.verifiedAt)
            assertNull(stored.hashedRevision)
        }
    }

    @Test
    fun `unknown quality never qualifies for other sources or moving media`() = runTest {
        val photo = database.assetDao().insert(AssetEntity(mediaType = MediaType.PHOTO))
        for (kind in SourceKind.entries - setOf(SourceKind.LOCAL_FOLDER, SourceKind.DEVICE_GALLERY)) {
            addCopy(photo, fixture.connect(kind), "photo", InstanceQuality.UNKNOWN)
        }
        assertNull(fixture.library.observeOriginal(photo).first())
        for (type in listOf(MediaType.VIDEO, MediaType.LIVE_PHOTO)) {
            val asset = database.assetDao().insert(AssetEntity(mediaType = type))
            addCopy(asset, fixture.connect(), "folder", InstanceQuality.UNKNOWN)
            addCopy(asset, fixture.connect(SourceKind.DEVICE_GALLERY), "gallery", InstanceQuality.UNKNOWN)
            assertNull(fixture.library.observeOriginal(asset).first())
        }
    }

    @Test
    fun `original outranks an earlier local candidate and reduction restores the fallback`() = runTest {
        val asset = database.assetDao().insert(AssetEntity(mediaType = MediaType.PHOTO))
        val folder = fixture.connect()
        val gallery = fixture.connect(SourceKind.DEVICE_GALLERY)
        addCopy(asset, folder, "local", InstanceQuality.UNKNOWN)
        val preferred = addCopy(asset, gallery, "preferred")
        val updates = Channel<LibraryOriginal?>(Channel.UNLIMITED)
        backgroundScope.launch { fixture.library.observeOriginal(asset).collect { updates.send(it) } }
        assertEquals("preferred", updates.receive()?.ref?.key)
        val row = assertNotNull(database.instanceDao().getById(preferred))
        database.instanceDao().update(row.copy(quality = InstanceQuality.REDUCED))
        assertEquals("local", updates.receive()?.ref?.key)
        database.instanceDao().update(row)
        assertEquals("preferred", updates.receive()?.ref?.key)
    }

    @Test
    fun `reindexing quality alone revokes and restores viewing for the same revision`() = runTest {
        val folder = fixture.connect()
        val photo = fixture.media(folder, "local")
        fixture.full(folder, photo)
        val asset = fixture.copy(folder, photo.ref.key).assetId
        assertEquals(photo.ref, fixture.library.observeOriginal(asset).first()?.ref)
        fixture.full(folder, photo.copy(quality = MediaQuality.REDUCED))
        assertNull(fixture.library.observeOriginal(asset).first())
        fixture.full(folder, photo)
        assertEquals(photo.ref, fixture.library.observeOriginal(asset).first()?.ref)
    }

    @Test
    fun `both quality paths require present accessible copies and pinned revisions`() = runTest {
        val source = fixture.connect()
        val disabled = fixture.connect(SourceKind.DEVICE_GALLERY)
        val disabledRow = assertNotNull(database.sourceDao().getById(disabled))
        database.sourceDao().update(disabledRow.copy(status = SourceStatus.DISABLED))
        val asset = database.assetDao().insert(AssetEntity(mediaType = MediaType.PHOTO))
        val reduced = addCopy(asset, source, "reduced", InstanceQuality.REDUCED)
        addCopy(asset, source, "missing", state = InstanceState.MISSING)
        addCopy(asset, source, "trashed", state = InstanceState.TRASHED)
        addCopy(asset, source, "inaccessible", accessible = false)
        addCopy(asset, source, "unpinned", revision = null)
        addCopy(asset, source, "blank", revision = "\t ")
        addCopy(asset, disabled, "disabled")
        addCopy(asset, disabled, "disabled-local", InstanceQuality.UNKNOWN)
        addCopy(asset, source, "offline", InstanceQuality.UNKNOWN, accessible = false)
        addCopy(asset, source, "gone", InstanceQuality.UNKNOWN, state = InstanceState.MISSING)
        addCopy(asset, source, "null", InstanceQuality.UNKNOWN, revision = null)
        addCopy(asset, source, "empty", InstanceQuality.UNKNOWN, revision = "")
        addCopy(asset, source, "whitespace", InstanceQuality.UNKNOWN, revision = "\t ")
        database.assetDao().setBestInstance(asset, reduced)

        assertNull(fixture.library.observeOriginal(asset).first())
        assertNull(fixture.library.observeOriginal(Long.MAX_VALUE).first())
        addCopy(asset, source, "original")
        addCopy(asset, source, "second-original")
        assertEquals(
            LibraryOriginal(asset, RemoteRef(source, "original", "r1"), SourceMediaType.PHOTO, "original.jpg"),
            fixture.library.observeOriginal(asset).first(),
        )
    }

    @Test
    fun `observation updates when the revision asset type or source changes`() = runTest {
        val folder = fixture.connect()
        val gallery = fixture.connect(SourceKind.DEVICE_GALLERY)
        val assetRow = AssetEntity(mediaType = MediaType.PHOTO)
        val asset = database.assetDao().insert(assetRow)
        val originalId = addCopy(asset, folder, "original")
        val alternateId = addCopy(asset, gallery, "alternate")
        addCopy(asset, gallery, "reduced", InstanceQuality.REDUCED)
        val updates = Channel<LibraryOriginal?>(Channel.UNLIMITED)
        backgroundScope.launch { fixture.library.observeOriginal(asset).collect { updates.send(it) } }

        assertEquals(RemoteRef(folder, "original", "r1"), updates.receive()?.ref)
        val original = assertNotNull(database.instanceDao().getById(originalId))
        database.instanceDao().update(original.copy(revision = "r2", fileName = "file:///private/original.jpg"))
        val updated = assertNotNull(updates.receive())
        assertEquals(RemoteRef(folder, "original", "r2"), updated.ref)
        assertNull(updated.fileName)

        database.assetDao().update(assetRow.copy(id = asset, mediaType = MediaType.VIDEO))
        assertEquals(SourceMediaType.VIDEO, updates.receive()?.type)

        val folderRow = assertNotNull(database.sourceDao().getById(folder))
        database.sourceDao().update(folderRow.copy(status = SourceStatus.DISABLED))
        assertEquals(RemoteRef(gallery, "alternate", "r1"), updates.receive()?.ref)

        database.instanceIndexDao().setAccessibility(listOf(alternateId), accessible = false)
        assertNull(updates.receive())
    }

    @Test
    fun `video observation only follows accessible pinned copies of the requested local kind`() = runTest {
        val kinds = listOf(SourceKind.DEVICE_GALLERY, SourceKind.LOCAL_FOLDER)
        for (kind in kinds) {
            val other = kinds.single { it != kind }
            val sourceId = fixture.connect(kind)
            val asset = database.assetDao().insert(AssetEntity(mediaType = MediaType.VIDEO))
            addCopy(asset, fixture.connect(other), "foreign")
            addCopy(asset, sourceId, "reduced", InstanceQuality.REDUCED)
            addCopy(asset, sourceId, "missing", state = InstanceState.MISSING)
            addCopy(asset, sourceId, "trashed", state = InstanceState.TRASHED)
            addCopy(asset, sourceId, "null", revision = null)
            addCopy(asset, sourceId, "blank", revision = "\t ")
            val updates = Channel<LibraryOriginal?>(Channel.UNLIMITED)
            val candidates = if (kind == SourceKind.LOCAL_FOLDER) {
                fixture.library.observeFolderVideo(asset)
            } else {
                fixture.library.observeGalleryVideo(asset)
            }
            backgroundScope.launch { candidates.collect { updates.send(it) } }
            assertNull(updates.receive())

            addCopy(asset, sourceId, "fallback", InstanceQuality.UNKNOWN)
            val fallback = assertNotNull(updates.receive())
            assertEquals(SourceMediaType.VIDEO, fallback.type)
            assertEquals(RemoteRef(sourceId, "fallback", "r1"), fallback.ref)
            val preferred = addCopy(asset, sourceId, "preferred")
            assertEquals("preferred", updates.receive()?.ref?.key)
            database.instanceIndexDao().setAccessibility(listOf(preferred), accessible = false)
            assertEquals(fallback, updates.receive())
            val source = assertNotNull(database.sourceDao().getById(sourceId))
            database.sourceDao().update(source.copy(status = SourceStatus.DISABLED))
            assertNull(updates.receive())
        }
    }

    @Test
    fun `gallery photos and live photos are never video candidates`() = runTest {
        val gallery = fixture.connect(SourceKind.DEVICE_GALLERY)
        for (type in listOf(MediaType.PHOTO, MediaType.LIVE_PHOTO)) {
            val asset = database.assetDao().insert(AssetEntity(mediaType = type))
            addCopy(asset, gallery, type.name)
            assertNull(fixture.library.observeGalleryVideo(asset).first())
        }
    }

    private suspend fun addCopy(
        asset: Long,
        source: Long,
        key: String,
        quality: InstanceQuality = InstanceQuality.ORIGINAL,
        state: InstanceState = InstanceState.PRESENT,
        accessible: Boolean = true,
        revision: String? = "r1",
    ): Long = database.instanceDao().insert(
        InstanceEntity(
            assetId = asset,
            sourceId = source,
            remoteKey = key,
            quality = quality,
            state = state,
            isAccessible = accessible,
            revision = revision,
            fileName = "$key.jpg",
            lastSeenAt = fixture.now.toEpochMilliseconds(),
        ),
    )
}
