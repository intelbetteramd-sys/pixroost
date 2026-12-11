package app.pixroost.android.library

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** Feed previews need media access only. Location metadata is never requested here. */
internal object GalleryPermissions {
    fun canRead(context: Context): Boolean =
        requested().any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun isLimited(context: Context): Boolean {
        val full = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
                .all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        } else {
            canRead(context)
        }
        return canRead(context) && !full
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
