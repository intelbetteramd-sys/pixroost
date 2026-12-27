package app.pixroost.sources.gallery.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.gallery.data.model.GalleryAccess

/** Permission state is read afresh, never persisted. UI requests these only after an explicit user action. */
object MediaStoreAccess {
    internal fun readableTypes(context: Context): List<MediaType> {
        val access = current(context)
        if (!access.canRead) throw GalleryAccessException()
        return buildList {
            if (access.images || access.selected) add(MediaType.PHOTO)
            if (access.videos || access.selected) add(MediaType.VIDEO)
        }
    }

    internal fun requireReadable(context: Context, type: MediaType) {
        if (type !in readableTypes(context)) throw GalleryAccessException()
    }

    internal fun requireOriginalVideo(context: Context) {
        requireReadable(context, MediaType.VIDEO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val location = context.checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION)
            if (location != PackageManager.PERMISSION_GRANTED) throw GalleryAccessException()
        }
    }

    fun current(context: Context): GalleryAccess {
        fun granted(permission: String): Boolean =
            context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GalleryAccess(
                images = granted(Manifest.permission.READ_MEDIA_IMAGES),
                videos = granted(Manifest.permission.READ_MEDIA_VIDEO),
                selected = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                    granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED),
            )
        } else {
            val readable = granted(Manifest.permission.READ_EXTERNAL_STORAGE)
            GalleryAccess(readable, readable, selected = false)
        }
    }

    fun requestedPermissions(): Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.READ_MEDIA_IMAGES)
            add(Manifest.permission.READ_MEDIA_VIDEO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            }
        } else {
            add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(Manifest.permission.ACCESS_MEDIA_LOCATION)
    }.toTypedArray()
}
