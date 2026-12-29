package app.pixroost.android.library

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import app.pixroost.app.ui.firstrun.PartialGalleryAccess

/** Feed previews need media access only. Location metadata is never requested here. */
internal object GalleryPermissions {
    fun canRead(context: Context): Boolean =
        requested().any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun isLimited(context: Context): Boolean = partial(context) != null

    fun partial(context: Context): PartialGalleryAccess? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        fun granted(name: String) = context.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED
        val photos = granted(Manifest.permission.READ_MEDIA_IMAGES)
        val videos = granted(Manifest.permission.READ_MEDIA_VIDEO)
        val selection = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        return when {
            photos && videos -> null
            photos && selection -> PartialGalleryAccess.PhotosAndSelectedVideos
            videos && selection -> PartialGalleryAccess.VideosAndSelectedPhotos
            photos -> PartialGalleryAccess.Photos
            videos -> PartialGalleryAccess.Videos
            selection -> PartialGalleryAccess.Selected
            else -> null
        }
    }

    fun requested(): Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.READ_MEDIA_IMAGES)
            add(Manifest.permission.READ_MEDIA_VIDEO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            }
        } else {
            add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }.toTypedArray()
}
