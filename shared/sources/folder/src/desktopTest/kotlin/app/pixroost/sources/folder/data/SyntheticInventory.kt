package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.folder.data.ScanBenchmarkConstants.SOURCE_ID
import app.pixroost.sources.gallery.data.GalleryMediaSource
import app.pixroost.sources.gallery.data.MediaStoreGateway
import app.pixroost.sources.gallery.data.model.GalleryAccess
import app.pixroost.sources.gallery.data.model.GallerySnapshot
import app.pixroost.sources.gallery.data.model.GalleryVolume
import kotlin.time.Instant

/** Recreate strings and rows on each query. Only the source can keep an inventory alive. */
internal class SyntheticInventory(private val size: Int, percent: Int) {
    private val changed = size * percent / ScanBenchmarkConstants.PERCENT_SCALE
    var cycle = 0

    val expectedRows: Int get() = if (cycle == 0) size else changed

    fun folder() = FolderMediaSource(SOURCE_ID, Files(), DefaultDispatcherProvider, watcher = null)

    fun gallery() = GalleryMediaSource(SOURCE_ID, Gateway(), DefaultDispatcherProvider)

    private fun revision(index: Int) = if (index < changed) cycle.toLong() else 0L

    private fun row(index: Int, key: String): SourceMedia {
        val version = revision(index)
        val timestamp = ScanBenchmarkConstants.EPOCH_SECONDS + index
        return SourceMedia(
            ref = RemoteRef(SOURCE_ID, key, "revision-$version"),
            type = MediaType.PHOTO,
            fileName = "IMG_$index.jpg",
            mimeType = "image/jpeg",
            sizeBytes = ScanBenchmarkConstants.FILE_BYTES + index + version,
            takenAt = Instant.fromEpochSeconds(timestamp),
            modifiedAt = Instant.fromEpochSeconds(timestamp + version),
        )
    }

    private inner class Files : FolderFiles {
        override suspend fun rootIdentity() = "benchmark"

        override suspend fun scan(verifyRoot: (String?) -> Unit): FolderSnapshot {
            val root = rootIdentity()
            verifyRoot(root)
            return FolderSnapshot(root, List(size) { row(it, "DCIM/Camera/IMG_$it.jpg") })
        }

        override suspend fun open(ref: RemoteRef, expectedRoot: String?): Nothing = error("Scan only")
        override suspend fun validatePreview(ref: RemoteRef, rootIdentity: String): Nothing = error("Scan only")
        override suspend fun thumbnail(ref: RemoteRef, sizePx: Int, rootIdentity: String): Nothing = error("Scan only")
    }

    private inner class Gateway : MediaStoreGateway {
        private fun key(index: Int) = "content://media/external_primary/file/${index + 1}"

        override suspend fun snapshot() = GallerySnapshot(
            GalleryAccess(images = true, videos = true, selected = false),
            listOf(GalleryVolume("external_primary", "v1", if (changed == 0) 0L else cycle.toLong())),
        )

        override suspend fun read(volume: GalleryVolume, sinceGeneration: Long?): List<SourceMedia> {
            val count = if (sinceGeneration == null) size else changed
            return buildList(count) {
                repeat(count) { index ->
                    if (sinceGeneration == null || revision(index) > sinceGeneration) add(row(index, key(index)))
                }
            }
        }

        override suspend fun readKeys(volume: GalleryVolume) = (0 until size).mapTo(HashSet(size), ::key)

        override suspend fun find(ref: RemoteRef): Nothing = error("Scan only")
        override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): Nothing = error("Scan only")
        override suspend fun open(ref: RemoteRef): Nothing = error("Scan only")
    }
}
