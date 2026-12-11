package app.pixroost.sources.gallery.data

import android.content.ContentResolver
import android.os.Build
import android.os.CancellationSignal
import android.util.Size
import app.pixroost.sources.previews.domain.PreviewConstants
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class AndroidGalleryThumbnails(private val resolver: ContentResolver) {
    private val legacy = LegacyGalleryThumbnail(resolver)

    // Platform failures must resume the cancellable boundary with their exception.
    @Suppress("TooGenericExceptionCaught")
    suspend fun load(key: MediaStoreKey, sizePx: Int): ByteArray = suspendCancellableCoroutine { continuation ->
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        val bound = sizePx.coerceIn(1, PreviewConstants.MAX_SIDE_PX)
        try {
            signal.throwIfCanceled()
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.loadThumbnail(key.uri(), Size(bound, bound), signal)
            } else {
                legacy.load(key, bound, signal)
            }
            continuation.resume(GalleryPreviewPng.encode(bitmap, bound, signal))
        } catch (error: Exception) {
            continuation.resumeWithException(error)
        }
    }
}
