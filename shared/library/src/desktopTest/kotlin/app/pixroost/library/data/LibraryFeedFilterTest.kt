package app.pixroost.library.data

import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.entity.InstanceEntity
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.InstanceQuality
import app.pixroost.database.model.InstanceState
import app.pixroost.database.model.MediaType
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.library.domain.model.LibraryQuery
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import app.pixroost.sources.api.domain.model.SourceKind as LibrarySourceKind

class LibraryFeedFilterTest {
    private val fixture = LibraryFixture()
    private val database get() = fixture.database
    private val library get() = fixture.library

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `computer and cloud filters use every present copy from enabled sources`() = runTest {
        val cloud = fixture.connect(SourceKind.YANDEX_DISK)
        val gallery = fixture.connect(SourceKind.DEVICE_GALLERY)
        val folder = fixture.connect(SourceKind.LOCAL_FOLDER)
        val archive = fixture.connect(SourceKind.PIXROOST_ARCHIVE)
        val takeout = fixture.connect(SourceKind.GOOGLE_TAKEOUT)
        val disabled = source(SourceKind.LOCAL_FOLDER, SourceStatus.DISABLED)

        val folderAndCloud = asset().also {
            copy(it, cloud)
            copy(it, folder)
        }
        val archiveAndCloud = asset().also {
            copy(it, cloud)
            copy(it, archive)
        }
        val galleryAndCloud = asset().also {
            copy(it, cloud)
            copy(it, gallery)
        }
        val takeoutAndCloud = asset().also {
            copy(it, cloud)
            copy(it, takeout)
        }
        val takeoutOnly = asset().also { copy(it, takeout) }
        val cloudOnly = asset().also {
            copy(it, cloud)
            copy(it, folder, state = InstanceState.MISSING)
            copy(it, archive, state = InstanceState.TRASHED)
            copy(it, disabled)
        }
        asset().also { copy(it, disabled) }
        asset().also { copy(it, cloud, state = InstanceState.MISSING) }

        assertEquals(
            listOf(cloudOnly, takeoutOnly, takeoutAndCloud, galleryAndCloud, archiveAndCloud, folderAndCloud),
            items(LibraryFilter.All).map { it.assetId },
        )
        assertEquals(
            listOf(cloudOnly, takeoutOnly, takeoutAndCloud, galleryAndCloud),
            items(LibraryFilter.NotOnComputer).map { it.assetId },
        )
        assertEquals(listOf(cloudOnly), items(LibraryFilter.CloudOnly).map { it.assetId })
        assertEquals(listOf(cloud), items(LibraryFilter.CloudOnly).single().locations.map { it.sourceId })
        assertEquals(emptyList(), items(LibraryFilter.AtSource(disabled)))
    }

    @Test
    fun `each cloud provider is explicitly classified and video excludes live photos`() = runTest {
        val cloudKinds = listOf(
            SourceKind.YANDEX_DISK,
            SourceKind.DROPBOX,
            SourceKind.ONEDRIVE,
            SourceKind.WEBDAV,
            SourceKind.GOOGLE_PHOTOS_PICKER,
        )
        val cloudAssets = cloudKinds.map { kind -> asset().also { copy(it, fixture.connect(kind)) } }
        val folder = fixture.connect(SourceKind.LOCAL_FOLDER)
        asset(MediaType.LIVE_PHOTO).also { copy(it, folder) }
        val video = asset(MediaType.VIDEO).also { copy(it, folder) }
        asset(MediaType.VIDEO).also { copy(it, folder, state = InstanceState.MISSING) }

        assertEquals(cloudAssets.reversed(), items(LibraryFilter.CloudOnly).map { it.assetId })
        assertEquals(listOf(video), items(LibraryFilter.Videos).map { it.assetId })
    }

    @Test
    fun `source filtering chooses its own best copy and locations keep each usable source once`() = runTest {
        val folder = fixture.connect(SourceKind.LOCAL_FOLDER)
        val cloud = fixture.connect(SourceKind.DROPBOX)
        val empty = fixture.connect(SourceKind.WEBDAV)
        val disabled = source(SourceKind.ONEDRIVE, SourceStatus.DISABLED)
        val shared = asset()
        copy(shared, folder, key = "folder-original", quality = InstanceQuality.ORIGINAL)
        copy(shared, cloud, key = "cloud-reduced", quality = InstanceQuality.REDUCED)
        copy(shared, cloud, key = "cloud-unknown")
        copy(shared, cloud, key = "cloud-missing", state = InstanceState.MISSING, quality = InstanceQuality.ORIGINAL)
        copy(shared, disabled, key = "disabled")
        asset().also { copy(it, folder, key = "folder-only") }
        asset().also { copy(it, cloud, key = "cloud-trashed", state = InstanceState.TRASHED) }

        val all = items(LibraryFilter.All).single { it.assetId == shared }
        val atCloud = items(LibraryFilter.AtSource(cloud)).single()
        assertEquals("folder-original", all.bestCopy.key)
        assertEquals("cloud-unknown", atCloud.bestCopy.key)
        assertEquals(all.locations, atCloud.locations)
        assertEquals(listOf(folder, cloud), atCloud.locations.map { it.sourceId })
        assertEquals(listOf(LibrarySourceKind.LOCAL_FOLDER, LibrarySourceKind.DROPBOX), all.locations.map { it.kind })
        assertEquals(listOf("Test source", "Test source"), all.locations.map { it.title })

        val sources = library.getSources()
        assertEquals(listOf(folder, cloud, empty), sources.map { it.sourceId })
        assertEquals(listOf(2L, 1L, 0L), sources.map { it.itemCount })
        assertEquals(LibrarySourceKind.WEBDAV, sources.last().kind)
        assertEquals("Test source", sources.last().title)
        assertEquals(emptyList(), items(LibraryFilter.AtSource(empty)))
    }

    private suspend fun source(kind: SourceKind, status: SourceStatus): Long =
        database.sourceDao().insert(SourceEntity(kind = kind, title = "Source", status = status))

    private suspend fun asset(type: MediaType = MediaType.PHOTO): Long =
        database.assetDao().insert(AssetEntity(mediaType = type))

    private suspend fun copy(
        assetId: Long,
        sourceId: Long,
        key: String = "asset-$assetId",
        state: InstanceState = InstanceState.PRESENT,
        quality: InstanceQuality = InstanceQuality.UNKNOWN,
    ) {
        database.instanceDao().insert(
            InstanceEntity(
                assetId = assetId,
                sourceId = sourceId,
                remoteKey = key,
                quality = quality,
                state = state,
                lastSeenAt = 0,
            ),
        )
    }

    private suspend fun items(filter: LibraryFilter): List<LibraryItem> =
        library.getPage(20, timeZone = TimeZone.UTC, query = LibraryQuery(filter)).groups.flatMap { it.items }
}
