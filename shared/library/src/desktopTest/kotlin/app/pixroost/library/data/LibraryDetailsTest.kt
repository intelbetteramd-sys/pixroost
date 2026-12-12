package app.pixroost.library.data

import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.entity.InstanceEntity
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.InstanceQuality
import app.pixroost.database.model.InstanceState
import app.pixroost.database.model.MediaType
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus
import app.pixroost.library.domain.model.LibraryAssetDetails
import app.pixroost.library.domain.model.LibraryCopyAvailability
import app.pixroost.library.domain.model.LibraryCopyQuality
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant
import app.pixroost.sources.api.domain.model.MediaType as ApiMediaType
import app.pixroost.sources.api.domain.model.SourceKind as ApiSourceKind

class LibraryDetailsTest {
    private val fixture = LibraryFixture()
    private val database get() = fixture.database
    private val library get() = fixture.library

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `details report all indexed copies while preview follows current feed eligibility`() = runTest {
        val folder = fixture.connect()
        val disabled = disabledCloud()
        val asset = videoAsset()
        val id = database.assetDao().insert(asset)
        val reduced = copy(id, folder, "reduced", InstanceQuality.REDUCED)
        val hidden = copy(id, folder, "hidden", InstanceQuality.ORIGINAL, accessible = false)
        val offline = copy(id, disabled, "offline", InstanceQuality.ORIGINAL)
        val unknown = copy(id, folder, "unknown", InstanceQuality.UNKNOWN)
        val missing = copy(id, disabled, "missing", state = InstanceState.MISSING)
        val trashed = copy(id, folder, "trashed", state = InstanceState.TRASHED)
        database.assetDao().setBestInstance(id, hidden)
        val rowsBefore = database.instanceDao().getByAsset(id)
        val sourceBefore = database.sourceDao().getById(disabled)

        val details = assertNotNull(library.observeDetails(id).first())
        assertEquals(id, details.assetId)
        assertEquals(ApiMediaType.VIDEO, details.type)
        assertEquals(fixture.now, details.takenAt)
        assertEquals(1920, details.width)
        assertEquals(1080, details.height)
        assertEquals(4700L, details.durationMillis)
        val copies = details.copies.associateBy { it.instanceId }
        assertEquals(
            mapOf(
                reduced to LibraryCopyAvailability.Available,
                hidden to LibraryCopyAvailability.Inaccessible,
                offline to LibraryCopyAvailability.SourceUnavailable,
                unknown to LibraryCopyAvailability.Available,
                missing to LibraryCopyAvailability.Missing,
                trashed to LibraryCopyAvailability.Trashed,
            ),
            copies.mapValues { it.value.availability },
        )
        assertEquals(folder, copies.getValue(unknown).sourceId)
        assertEquals(ApiSourceKind.LOCAL_FOLDER, copies.getValue(unknown).sourceKind)
        assertEquals("Test source", copies.getValue(unknown).sourceTitle)
        assertEquals(ApiSourceKind.YANDEX_DISK, copies.getValue(offline).sourceKind)
        assertEquals(LibraryCopyQuality.Reduced, copies.getValue(reduced).quality)
        assertEquals(LibraryCopyQuality.Original, copies.getValue(hidden).quality)
        assertEquals(LibraryCopyQuality.Unknown, copies.getValue(unknown).quality)
        assertEquals("reduced.mp4", copies.getValue(reduced).fileName)
        assertEquals("video/mp4", copies.getValue(reduced).mimeType)
        assertEquals(128L, copies.getValue(reduced).sizeBytes)
        assertNull(copies.getValue(hidden).fileName)
        assertNull(copies.getValue(unknown).fileName)
        assertNull(copies.getValue(unknown).mimeType)
        assertNull(copies.getValue(unknown).sizeBytes)
        val preview = assertNotNull(details.previewItem)
        assertEquals("unknown", preview.bestCopy.key)
        assertEquals("revision", preview.bestCopy.revision)
        assertEquals(fixture.page().groups.single().items.single(), preview)
        assertEquals(asset.copy(id = id, bestInstanceId = hidden), database.assetDao().getById(id))
        assertEquals(rowsBefore, database.instanceDao().getByAsset(id))
        assertEquals(sourceBefore, database.sourceDao().getById(disabled))
    }

    private fun videoAsset() = AssetEntity(
        mediaType = MediaType.VIDEO,
        takenAt = fixture.now.toEpochMilliseconds(),
        width = 1920,
        height = 1080,
        durationMs = 4700,
    )

    private suspend fun disabledCloud() = database.sourceDao().insert(
        SourceEntity(
            kind = SourceKind.YANDEX_DISK,
            title = "Cloud",
            configJson = """{"credential":"private"}""",
            status = SourceStatus.DISABLED,
        ),
    )

    @Test
    fun `live details update metadata and lose the preview as copies become unavailable`() = runTest {
        val folder = fixture.connect()
        val gallery = fixture.connect(SourceKind.DEVICE_GALLERY)
        val asset = AssetEntity(mediaType = MediaType.PHOTO)
        val id = database.assetDao().insert(asset)
        val original = copy(id, folder, "original", InstanceQuality.ORIGINAL)
        val fallback = copy(id, gallery, "fallback", InstanceQuality.REDUCED)
        val updates = Channel<LibraryAssetDetails?>(Channel.BUFFERED)
        backgroundScope.launch {
            library.observeDetails(id).distinctUntilChanged().collect { updates.send(it) }
        }

        val initial = assertNotNull(updates.receive())
        assertEquals("original", initial.previewItem?.bestCopy?.key)
        assertNull(initial.takenAt)
        assertNull(initial.width)
        assertNull(initial.height)
        assertNull(initial.durationMillis)

        database.assetDao().update(asset.copy(id = id, takenAt = 123))
        assertEquals(Instant.fromEpochMilliseconds(123), updates.receive()?.takenAt)

        database.instanceIndexDao().setAccessibility(listOf(original), accessible = false)
        val masked = assertNotNull(updates.receive())
        assertEquals("fallback", masked.previewItem?.bestCopy?.key)
        assertEquals(LibraryCopyAvailability.Inaccessible, masked.copies.first().availability)

        val source = assertNotNull(database.sourceDao().getById(gallery))
        database.sourceDao().update(source.copy(status = SourceStatus.DISABLED))
        val disabled = assertNotNull(updates.receive())
        assertNull(disabled.previewItem)
        assertEquals(LibraryCopyAvailability.SourceUnavailable, disabled.copies.last().availability)

        database.sourceDao().delete(source)
        val removed = assertNotNull(updates.receive())
        assertEquals(listOf(original), removed.copies.map { it.instanceId })
        assertNull(removed.previewItem)
        assertNull(database.instanceDao().getById(fallback))

        database.sourceDao().delete(assertNotNull(database.sourceDao().getById(folder)))
        val orphan = assertNotNull(updates.receive())
        assertEquals(emptyList(), orphan.copies)
        assertNull(orphan.previewItem)
        assertNull(library.observeDetails(Long.MAX_VALUE).first())
    }

    private suspend fun copy(
        assetId: Long,
        sourceId: Long,
        key: String,
        quality: InstanceQuality = InstanceQuality.UNKNOWN,
        state: InstanceState = InstanceState.PRESENT,
        accessible: Boolean = true,
    ): Long = database.instanceDao().insert(
        InstanceEntity(
            assetId = assetId,
            sourceId = sourceId,
            remoteKey = key,
            quality = quality,
            state = state,
            isAccessible = accessible,
            lastSeenAt = fixture.now.toEpochMilliseconds(),
            revision = "revision",
            fileName = when (key) {
                "reduced" -> "reduced.mp4"
                "hidden" -> "file:///private/hidden.mp4"
                else -> null
            },
            mimeType = if (key == "reduced") "video/mp4" else null,
            sizeBytes = if (key == "reduced") 128 else null,
        ),
    )
}
