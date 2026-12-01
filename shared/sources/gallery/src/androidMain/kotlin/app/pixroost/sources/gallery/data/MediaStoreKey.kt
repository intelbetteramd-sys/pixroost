package app.pixroost.sources.gallery.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import app.pixroost.sources.api.domain.model.MediaType

/** Canonical item identity. Arbitrary content URIs, paths and authorities are never accepted as keys. */
internal data class MediaStoreKey(val volume: String, val type: MediaType, val id: Long) {
    val value: String get() = "$volume/${if (type == MediaType.PHOTO) "image" else "video"}/$id"

    fun uri(): Uri = ContentUris.withAppendedId(collection(volume, type), id)

    override fun toString(): String = "MediaStoreKey(type=$type)"

    companion object {
        fun collection(volume: String, type: MediaType): Uri = when (type) {
            MediaType.PHOTO -> MediaStore.Images.Media.getContentUri(volume)
            MediaType.VIDEO -> MediaStore.Video.Media.getContentUri(volume)
            MediaType.LIVE_PHOTO -> error("MediaStore does not expose Live Photo pairs")
        }

        fun parse(value: String): MediaStoreKey? {
            val parts = value.split('/')
            if (parts.size != PART_COUNT || !parts[0].matches(Regex("[a-zA-Z0-9_-]+"))) return null
            val type = when (parts[1]) {
                "image" -> MediaType.PHOTO
                "video" -> MediaType.VIDEO
                else -> null
            }
            val id = parts[2].toLongOrNull()?.takeIf { it > 0 }
            return if (type != null && id != null) {
                MediaStoreKey(parts[0], type, id).takeIf { it.value == value }
            } else {
                null
            }
        }

        private const val PART_COUNT = 3
    }
}
