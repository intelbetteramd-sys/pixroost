package app.pixroost.android.library

import android.content.ContentResolver
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching

/** Observe the MediaStore root so image and video changes on removable volumes also reach the feed. */
internal class GalleryMediaObserver(resolver: ContentResolver, onMediaChange: () -> Unit) {
    private val resolver = resolver
    private var registered = false
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = onMediaChange()
    }

    fun register(): AppResult<Unit> =
        appCatching({ if (it is SecurityException) PermissionDeniedError() else StorageError() }) {
            if (!registered) {
                resolver.registerContentObserver(Uri.parse("content://${MediaStore.AUTHORITY}"), true, observer)
                registered = true
            }
        }

    fun unregister(): AppResult<Unit> = appCatching({ StorageError() }) {
        if (registered) {
            try {
                resolver.unregisterContentObserver(observer)
            } finally {
                registered = false
            }
        }
    }
}
