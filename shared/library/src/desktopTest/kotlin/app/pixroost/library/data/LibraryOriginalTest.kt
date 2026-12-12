package app.pixroost.library.data

import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.entity.InstanceEntity
import app.pixroost.database.model.InstanceQuality
import app.pixroost.database.model.InstanceState
import app.pixroost.database.model.MediaType
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus
import app.pixroost.library.domain.model.LibraryOriginal
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import app.pixroost.sources.api.domain.model.MediaType as SourceMediaType

class LibraryOriginalTest {
    private val fixture = LibraryFixture()
    private val database get() = fixture.database

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `only accessible present originals with a known revision qualify`() = runTest {
        val source = fixture.connect()
        val disabled = fixture.connect(SourceKind.DEVICE_GALLERY)
        val disabledRow = assertNotNull(database.sourceDao().getById(disabled))
        database.sourceDao().update(disabledRow.copy(status = SourceStatus.DISABLED))
        val asset = database.assetDao().insert(AssetEntity(mediaType = MediaType.PHOTO))
        val reduced = addCopy(asset, source, "reduced", InstanceQuality.REDUCED)
        addCopy(asset, source, "unknown", InstanceQuality.UNKNOWN)
        addCopy(asset, source, "missing", state = InstanceState.MISSING)
        addCopy(asset, source, "trashed", state = InstanceState.TRASHED)
        addCopy(asset, source, "inaccessible", accessible = false)
        addCopy(asset, source, "unpinned", revision = null)
        addCopy(asset, source, "blank", revision = "\t ")
        addCopy(asset, disabled, "disabled")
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
