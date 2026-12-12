package app.pixroost.sources.gallery.data

import android.app.Application
import android.graphics.Bitmap
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.gallery.data.model.GallerySnapshot
import app.pixroost.sources.gallery.data.model.GalleryVolume
import kotlinx.io.RawSource
import java.io.ByteArrayOutputStream

/** Models the provider's per-item selection while Android's actual partial permission remains granted. */
internal class SelectedGalleryGateway(private val application: Application) : MediaStoreGateway {
    val first = RemoteRef(7, "external_primary/image/42", "r1")
    val second = RemoteRef(7, "external_primary/image/43", "r1")
    var selected = setOf(first.key, second.key)
    var thumbnailRequests = 0
        private set
    var originalRequests = 0
        private set
    private val volume = GalleryVolume("external_primary", "v1", 1)

    override suspend fun snapshot() = GallerySnapshot(MediaStoreAccess.current(application), listOf(volume))

    override suspend fun find(ref: RemoteRef): SourceMedia? = ref.takeIf {
        MediaStoreAccess.current(application).canRead && it.key in selected
    }?.let { SourceMedia(it, MediaType.PHOTO, mimeType = "image/png", width = 32, height = 16) }

    override suspend fun read(volume: GalleryVolume, sinceGeneration: Long?): List<SourceMedia> =
        listOfNotNull(find(first), find(second))

    override suspend fun readKeys(volume: GalleryVolume): Set<String> = selected

    override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): ByteArray {
        check(find(ref) != null)
        thumbnailRequests++
        val bitmap = Bitmap.createBitmap(32, 16, Bitmap.Config.ARGB_8888)
        return try {
            ByteArrayOutputStream().use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
                out.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    override suspend fun open(ref: RemoteRef): RawSource {
        originalRequests++
        error("This scenario must never read an original")
    }
}
