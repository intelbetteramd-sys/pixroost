package app.pixroost.sources.gallery.data

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.core.result.appCatching
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.FileNotFoundException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Suppress("TooGenericExceptionCaught") // Resume the cancellable boundary with provider failures.
internal class AndroidGalleryOriginals(
    private val context: Context,
    private val sourceId: Long,
    private val find: suspend (RemoteRef) -> SourceMedia?,
) {
    private val resolver = context.contentResolver

    /** Call on IO. On success the caller owns the descriptor and must close it, including on cancellation. */
    suspend fun openVideo(ref: RemoteRef): AppResult<ParcelFileDescriptor> {
        val operation = currentCoroutineContext()
        operation.ensureActive()
        return appCatching({ error ->
            operation.ensureActive()
            when (error) {
                is CancellationException -> throw error
                is GalleryAccessException, is SecurityException -> PermissionDeniedError()
                is GalleryMissingException -> NotFoundError()
                is UnsupportedOperationException -> UnsupportedOperationError()
                else -> StorageError()
            }
        }) {
            val key = videoKey(ref)
            validateVideo(ref)
            operation.ensureActive()
            val descriptor = try {
                openDescriptor(key)
            } catch (_: GalleryMissingException) {
                missingVideo()
            } catch (error: UnsupportedOperationException) {
                // requireOriginal can fail this way when location access is withdrawn during open.
                MediaStoreAccess.requireOriginalVideo(context)
                throw error
            }
            var transferred = false
            try {
                validateVideo(ref)
                operation.ensureActive()
                transferred = true
                descriptor
            } finally {
                if (!transferred) appCatching { descriptor.close() }
            }
        }
    }

    private fun videoKey(ref: RemoteRef): MediaStoreKey {
        val key = ref.takeIf { it.sourceId == sourceId }?.key?.let(MediaStoreKey::parse)
        if (key == null || ref.revision.isNullOrBlank()) throw GalleryMissingException()
        if (key.type != MediaType.VIDEO) throw UnsupportedOperationException()
        return key
    }

    private suspend fun validateVideo(ref: RemoteRef) {
        MediaStoreAccess.requireOriginalVideo(context)
        val media = find(ref) ?: missingVideo()
        MediaStoreAccess.requireOriginalVideo(context)
        if (media.ref != ref) throw GalleryMissingException()
        val mime = media.mimeType
        if (media.type != MediaType.VIDEO || (mime != null && !mime.startsWith("video/", ignoreCase = true))) {
            throw UnsupportedOperationException()
        }
    }

    private fun missingVideo(): Nothing {
        MediaStoreAccess.requireOriginalVideo(context)
        // Selected-only access hides unselected items from item queries as if they were absent.
        if (!MediaStoreAccess.current(context).videos) throw GalleryAccessException()
        throw GalleryMissingException()
    }

    suspend fun openDescriptor(key: MediaStoreKey): ParcelFileDescriptor = suspendCancellableCoroutine { continuation ->
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        try {
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.setRequireOriginal(key.uri())
            } else {
                key.uri()
            }
            val descriptor = if (key.type == MediaType.VIDEO && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                openOriginalVideo(uri, signal)
            } else {
                openOriginal(uri, signal)
            }
            continuation.resume(descriptor, onCancellation = { _, value, _ -> appCatching { value.close() } })
        } catch (_: SecurityException) {
            continuation.resumeWithException(GalleryAccessException())
        } catch (_: FileNotFoundException) {
            continuation.resumeWithException(GalleryMissingException())
        } catch (error: Exception) {
            continuation.resumeWithException(error)
        }
    }

    // Request original encoding on the first open. Some providers cannot convert an already open FD.
    @android.annotation.TargetApi(Build.VERSION_CODES.S)
    private fun openOriginalVideo(uri: Uri, signal: CancellationSignal): ParcelFileDescriptor {
        val options = Bundle().apply { putBoolean(MediaStore.EXTRA_ACCEPT_ORIGINAL_MEDIA_FORMAT, true) }
        val asset = resolver.openTypedAssetFileDescriptor(uri, "*/*", options, signal) ?: throw FileNotFoundException()
        val descriptor = asset.parcelFileDescriptor
        val length = asset.declaredLength
        if (asset.startOffset != 0L ||
            (length != AssetFileDescriptor.UNKNOWN_LENGTH && length != descriptor.statSize)
        ) {
            asset.close()
            throw UnsupportedOperationException()
        }
        // The AssetFileDescriptor owns exactly this PFD. Transfer it to the playback session.
        return descriptor
    }

    private fun openOriginal(uri: Uri, signal: CancellationSignal): ParcelFileDescriptor {
        val descriptor = resolver.openFileDescriptor(uri, "r", signal) ?: throw FileNotFoundException()
        var original: ParcelFileDescriptor? = null
        var transferred = false
        try {
            original = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaStore.getOriginalMediaFormatFileDescriptor(context, descriptor)
            } else {
                descriptor
            }
            if (original !== descriptor) descriptor.close()
            transferred = true
            return original
        } finally {
            if (!transferred) {
                try {
                    original?.takeIf { it !== descriptor }?.close()
                } finally {
                    descriptor.close()
                }
            }
        }
    }
}
