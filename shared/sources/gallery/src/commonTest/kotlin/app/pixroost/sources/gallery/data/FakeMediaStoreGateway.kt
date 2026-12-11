package app.pixroost.sources.gallery.data

import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.gallery.data.model.GalleryAccess
import app.pixroost.sources.gallery.data.model.GallerySnapshot
import app.pixroost.sources.gallery.data.model.GalleryVolume
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.io.Buffer
import kotlinx.io.RawSource
import kotlin.time.Instant

internal class FakeMediaStoreGateway : MediaStoreGateway {
    companion object {
        const val SOURCE_ID = 7L
        val PRIMARY = GalleryVolume("primary", "v1", 10)
        val SECONDARY = GalleryVolume("card", "v2", 40)
    }

    class TrackingSource : RawSource by Buffer() {
        var closeCount = 0
            private set

        override fun close() {
            closeCount++
        }
    }

    private data class Row(val media: SourceMedia, val generation: Long)

    var access = GalleryAccess(images = true, videos = true, selected = false)
    var volumes = listOf(PRIMARY)
    var unavailableVolumes = emptySet<String>()
    val reads = mutableListOf<Pair<String, Long?>>()
    val keyReads = mutableListOf<String>()
    val opened = mutableListOf<TrackingSource>()
    var findCalls = 0
        private set
    var afterRead: suspend () -> Unit = {}
    var beforeFind: suspend () -> Unit = {}
    var beforeSnapshot: suspend () -> Unit = {}
    var beforeThumbnail: suspend () -> Unit = {}
    val thumbnails = mutableListOf<Pair<RemoteRef, Int>>()

    private val rows = mutableMapOf<String, MutableMap<String, Row>>()

    fun put(
        key: String,
        revision: String = "r1",
        volume: GalleryVolume = PRIMARY,
        generation: Long = 1,
        modifiedAt: Instant? = null,
        fileName: String? = null,
    ): SourceMedia {
        val ref = RemoteRef(SOURCE_ID, "${volume.name}/$key", revision)
        val media = SourceMedia(ref, MediaType.PHOTO, fileName = fileName, modifiedAt = modifiedAt)
        rows.getOrPut(volume.name) { mutableMapOf() }[ref.key] = Row(media, generation)
        return media
    }

    fun remove(media: SourceMedia, volume: GalleryVolume = PRIMARY) {
        rows[volume.name]?.remove(media.ref.key)
    }

    fun source(scheduler: TestCoroutineScheduler, knownVolumes: Set<String> = emptySet()): GalleryMediaSource {
        val dispatchers = object : DispatcherProvider {
            override val io = StandardTestDispatcher(scheduler)
            override val main = io
            override val default = io
        }
        return GalleryMediaSource(SOURCE_ID, this, dispatchers, knownVolumes)
    }

    override suspend fun snapshot(): GallerySnapshot {
        beforeSnapshot()
        return GallerySnapshot(access, volumes, unavailableVolumes)
    }

    override suspend fun read(volume: GalleryVolume, sinceGeneration: Long?): List<SourceMedia> {
        reads.add(volume.name to sinceGeneration)
        val result = rows[volume.name].orEmpty().values
            .filter { sinceGeneration == null || it.generation > sinceGeneration }
            .map { it.media }
        afterRead()
        return result
    }

    override suspend fun readKeys(volume: GalleryVolume): Set<String> {
        keyReads.add(volume.name)
        return rows[volume.name].orEmpty().keys.toSet()
    }

    override suspend fun find(ref: RemoteRef): SourceMedia? {
        findCalls++
        beforeFind()
        if (!access.canRead) throw GalleryAccessException()
        return rows.values.firstNotNullOfOrNull { it[ref.key]?.media }
    }

    override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): ByteArray {
        thumbnails += ref to sizePx
        beforeThumbnail()
        return byteArrayOf(1)
    }

    override suspend fun open(ref: RemoteRef): RawSource = TrackingSource().also { opened.add(it) }
}
