package app.pixroost.sources.previews.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.previews.domain.PreviewLoadException
import app.pixroost.sources.previews.domain.PreviewRequest
import app.pixroost.sources.previews.domain.PreviewSource
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.size.Size
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8

internal class PreviewInterceptor(
    private val resolver: PreviewSourceResolver,
    private val ioDispatcher: CoroutineDispatcher,
) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val data = requireNotNull(request.data as? PreviewRequest) { "Expected a PreviewRequest" }
        val ref = data.ref
        val (source, current) = withContext(ioDispatcher) {
            val connected = resolver.resolve(ref.sourceId) ?: throw PreviewLoadException(NotFoundError())
            if (connected.id != ref.sourceId) throw PreviewLoadException(NotFoundError())
            connected to validate(connected, ref)
        }
        val size = data.boundedSizePx
        val cacheKey = PreviewCacheKey.of(data)?.encodeUtf8()?.sha256()?.hex()
        val resolvedRequest = request.newBuilder()
            .data(ResolvedPreview(source, current, size, cacheKey))
            .memoryCacheKey(null as String?)
            .build()
        val result = chain
            .withRequest(resolvedRequest)
            .withSize(Size(size, size))
            .proceed()

        if (result is SuccessResult) {
            withContext(ioDispatcher) { validate(source, current) }
        }
        return result.withRequest(request)
    }

    private suspend fun validate(source: PreviewSource, ref: RemoteRef): RemoteRef {
        requireConnected(source, ref.sourceId)
        val current = when (val result = source.validatePreview(ref)) {
            is AppResult.Success -> result.value
            is AppResult.Failure -> throw PreviewLoadException(result.error)
        }
        if (!matches(ref, current)) throw PreviewLoadException(NotFoundError())
        requireConnected(source, ref.sourceId)
        return current
    }

    private suspend fun requireConnected(source: PreviewSource, sourceId: Long) {
        if (resolver.resolve(sourceId) !== source) throw PreviewLoadException(NotFoundError())
    }

    private fun matches(requested: RemoteRef, current: RemoteRef): Boolean {
        val sameItem = current.sourceId == requested.sourceId && current.key == requested.key
        val sameRevision = requested.revision == null || current.revision == requested.revision
        return sameItem && sameRevision
    }
}
