package app.pixroost.sources.previews.data

import app.pixroost.sources.previews.domain.PreviewRequest
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.size.Precision
import coil3.size.Scale
import coil3.size.Size
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8

internal class PreviewInterceptor(private val access: PreviewAccess, private val ioDispatcher: CoroutineDispatcher) :
    Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val data = requireNotNull(request.data as? PreviewRequest) { "Expected a PreviewRequest" }
        val ref = data.ref
        val (source, current) = withContext(ioDispatcher) {
            val connected = access.resolve(ref)
            connected to access.validate(connected, ref)
        }
        val size = data.boundedSizePx
        val cacheKey = PreviewCacheKey.of(data)?.encodeUtf8()?.sha256()?.hex()
        val resolvedRequest = request.newBuilder()
            .data(ResolvedPreview(source, current, size, cacheKey))
            .memoryCacheKey(null as String?)
            .scale(Scale.FIT)
            .precision(Precision.INEXACT)
            .build()
        val result = chain
            .withRequest(resolvedRequest)
            .withSize(Size(size, size))
            .proceed()

        if (result is SuccessResult) {
            withContext(ioDispatcher) { access.validate(source, current) }
        }
        return result.withRequest(request)
    }
}
