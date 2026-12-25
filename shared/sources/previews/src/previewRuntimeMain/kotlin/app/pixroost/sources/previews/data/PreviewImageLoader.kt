package app.pixroost.sources.previews.data

import app.pixroost.sources.previews.domain.PreviewRequest
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.key.Keyer
import coil3.request.CachePolicy
import kotlinx.coroutines.CoroutineDispatcher
import okio.Path

/**
 * Owns a dedicated Coil loader for [PreviewRequest] and its private preview cache directory.
 * Use one instance per directory and avoid Coil memory-cache placeholders, which precede validation.
 * Close after the owner's outstanding requests have stopped.
 */
class PreviewImageLoader(
    context: PlatformContext,
    cacheDirectory: Path,
    resolver: PreviewSourceResolver,
    ioDispatcher: CoroutineDispatcher,
) : AutoCloseable {
    private val access = PreviewAccess(resolver)

    private val cache = DiskCache.Builder()
        .directory(cacheDirectory)
        .maxSizeBytes(PreviewDiskCacheConstants.MAX_CACHE_BYTES)
        .cleanupCoroutineContext(ioDispatcher)
        .build()

    /** Pass this loader and a [PreviewRequest] to Coil. */
    val imageLoader: ImageLoader = runCatching {
        ImageLoader.Builder(context)
            .diskCache(cache)
            .networkCachePolicy(CachePolicy.DISABLED)
            .coroutineContext(ioDispatcher)
            .components {
                add(PreviewInterceptor(access, ioDispatcher))
                add(Keyer<ResolvedPreview> { data, _ -> data.cacheKey })
                add(PreviewFetcher.Factory(PreviewDiskCache(cache), access, ioDispatcher))
            }
            .build()
    }.onFailure { cache.shutdown() }.getOrThrow()

    override fun close() {
        try {
            imageLoader.shutdown()
        } finally {
            cache.shutdown()
        }
    }
}
