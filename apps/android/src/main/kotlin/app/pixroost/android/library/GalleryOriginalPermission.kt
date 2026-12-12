package app.pixroost.android.library

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** This permission is requested only by the explicit original-photo action, never by gallery connection. */
internal object GalleryOriginalPermission {
    fun granted(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        context.checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED
}
