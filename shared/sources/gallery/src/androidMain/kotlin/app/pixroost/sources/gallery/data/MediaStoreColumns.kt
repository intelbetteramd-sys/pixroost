package app.pixroost.sources.gallery.data

import android.database.Cursor
import android.os.Build
import android.provider.MediaStore
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.gallery.data.model.GalleryVolume
import java.io.IOException
import kotlin.time.Instant

internal object MediaStoreColumns {
    fun projection(type: MediaType): Array<String> = buildList {
        add(MediaStore.MediaColumns._ID)
        add(MediaStore.MediaColumns.DISPLAY_NAME)
        add(MediaStore.MediaColumns.MIME_TYPE)
        add(MediaStore.MediaColumns.SIZE)
        add(MediaStore.MediaColumns.WIDTH)
        add(MediaStore.MediaColumns.HEIGHT)
        add(MediaStore.MediaColumns.DATE_MODIFIED)
        add(MediaStore.Images.Media.DATE_TAKEN)
        if (type == MediaType.VIDEO) add(MediaStore.Video.Media.DURATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) add(MediaStore.MediaColumns.GENERATION_MODIFIED)
    }.toTypedArray()

    fun media(cursor: Cursor, sourceId: Long, volume: GalleryVolume, type: MediaType): SourceMedia {
        val id = number(cursor, MediaStore.MediaColumns._ID)?.takeIf { it > 0 } ?: throw IOException()
        val key = MediaStoreKey(volume.name, type, id).value
        val modified = number(cursor, MediaStore.MediaColumns.DATE_MODIFIED)?.takeIf { it > 0 }
        val size = number(cursor, MediaStore.MediaColumns.SIZE)?.takeIf { it >= 0 }
        val generation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            number(cursor, MediaStore.MediaColumns.GENERATION_MODIFIED)?.takeIf { it >= 0 } ?: throw IOException()
        } else {
            null
        }
        val revision = "${volume.version.length}:${volume.version}:$generation:$modified:$size"
        return SourceMedia(
            ref = RemoteRef(sourceId, key, revision),
            type = type,
            fileName = text(cursor, MediaStore.MediaColumns.DISPLAY_NAME),
            mimeType = text(cursor, MediaStore.MediaColumns.MIME_TYPE),
            sizeBytes = size,
            width = number(cursor, MediaStore.MediaColumns.WIDTH)?.takeIf { it > 0 }?.toInt(),
            height = number(cursor, MediaStore.MediaColumns.HEIGHT)?.takeIf { it > 0 }?.toInt(),
            durationMillis = if (type == MediaType.VIDEO) {
                number(cursor, MediaStore.Video.Media.DURATION)?.takeIf { it >= 0 }
            } else {
                null
            },
            takenAt = number(cursor, MediaStore.Images.Media.DATE_TAKEN)?.takeIf { it > 0 }
                ?.let(Instant::fromEpochMilliseconds),
            modifiedAt = modified?.let(Instant::fromEpochSeconds),
            fileId = key,
        )
    }

    private fun number(cursor: Cursor, name: String): Long? {
        val index = cursor.getColumnIndexOrThrow(name)
        return if (cursor.isNull(index)) null else cursor.getLong(index)
    }

    private fun text(cursor: Cursor, name: String): String? {
        val index = cursor.getColumnIndexOrThrow(name)
        return if (cursor.isNull(index)) null else cursor.getString(index)
    }
}
