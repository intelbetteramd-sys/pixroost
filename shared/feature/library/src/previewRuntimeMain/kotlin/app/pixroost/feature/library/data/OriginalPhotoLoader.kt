package app.pixroost.feature.library.data

import androidx.compose.ui.graphics.ImageBitmap
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.core.result.appCatching
import app.pixroost.library.domain.model.LibraryOriginal
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/** Reads a pinned original on demand. A loader owns one decode slot and retains no images. */
class OriginalPhotoLoader(private val resolver: PreviewSourceResolver, private val ioDispatcher: CoroutineDispatcher) {
    private val decodeSlot = Mutex()

    suspend fun load(original: LibraryOriginal): AppResult<ImageBitmap> = withContext(ioDispatcher) {
        val context = currentCoroutineContext()
        appCatching({ error ->
            context.ensureActive()
            when (error) {
                is CancellationException -> throw error
                is OriginalPhotoFailure -> error.error
                is UnsupportedOperationException -> UnsupportedOperationError(error)
                else -> StorageError(error)
            }
        }) {
            if (original.type != MediaType.PHOTO) throw UnsupportedOperationException("Expected a still photo")
            if (original.ref.revision.isNullOrBlank()) throw OriginalPhotoFailure(NotFoundError())
            decodeSlot.withLock {
                val source = resolver.resolve(original.ref.sourceId) ?: throw OriginalPhotoFailure(NotFoundError())
                val reader = OriginalPhotoReader(resolver, source, original.ref)
                val bitmap = decodeOriginalPhoto(reader)
                reader.validate()
                bitmap
            }
        }
    }
}
