package app.pixroost.feature.library.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.sources.api.domain.OriginalSource
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.previews.domain.PreviewSource
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class OriginalPhotoReader(
    private val resolver: PreviewSourceResolver,
    private val source: PreviewSource,
    private val ref: RemoteRef,
) {
    private val originalSource = source as? OriginalSource
        ?: throw UnsupportedOperationException("Source does not support bounded original reads")

    suspend fun validate() {
        val context = currentCoroutineContext()
        context.ensureActive()
        checkConnection()
        when (val live = originalSource.validateOriginal(ref, OriginalPhotoConstants.MAX_ENCODED_BYTES)) {
            is AppResult.Failure -> throw OriginalPhotoFailure(live.error)
            is AppResult.Success -> if (live.value != ref) throw OriginalPhotoFailure(NotFoundError())
        }
        checkConnection()
        context.ensureActive()
    }

    private suspend fun checkConnection() {
        if (resolver.resolve(ref.sourceId) !== source) throw OriginalPhotoFailure(NotFoundError())
    }

    suspend fun <T> read(block: (OriginalPhotoInput) -> T): T {
        validate()
        val context = currentCoroutineContext()
        val stream = when (val opened = originalSource.openOriginal(ref, OriginalPhotoConstants.MAX_ENCODED_BYTES)) {
            is AppResult.Success -> opened.value
            is AppResult.Failure -> throw OriginalPhotoFailure(opened.error)
        }
        return stream.use {
            val limited = OriginalPhotoInput(stream, context)
            val value = try {
                block(limited)
            } finally {
                // Native readers can replace an input exception with a generic decode failure.
                limited.checkRead()
            }
            limited.verifyEnd()
            value
        }
    }
}
