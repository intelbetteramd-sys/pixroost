package app.pixroost.sources.previews.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.sources.previews.domain.PreviewConstants
import app.pixroost.sources.previews.domain.PreviewLoadException
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okio.Buffer

internal class PreviewFetcher(
    private val data: ResolvedPreview,
    private val options: Options,
    private val disk: PreviewDiskCache,
    private val access: PreviewAccess,
    private val ioDispatcher: CoroutineDispatcher,
) : Fetcher {
    override suspend fun fetch(): SourceFetchResult = withContext(ioDispatcher) {
        val key = data.cacheKey
        val cached = key?.takeIf { options.diskCachePolicy.readEnabled }?.let(disk::read)
        val bytes = cached ?: generate()
        currentCoroutineContext().ensureActive()
        if (cached == null && key != null && options.diskCachePolicy.writeEnabled) {
            access.validate(data.source, data.ref)
            currentCoroutineContext().ensureActive()
            disk.write(key, bytes)
        }
        SourceFetchResult(
            source = ImageSource(Buffer().write(bytes), options.fileSystem),
            mimeType = "image/png",
            dataSource = if (cached != null) DataSource.DISK else DataSource.MEMORY,
        )
    }

    private suspend fun generate(): ByteArray {
        val bytes = when (val result = data.source.thumbnail(data.ref, data.sizePx)) {
            is AppResult.Success -> result.value
            is AppResult.Failure -> throw PreviewLoadException(result.error)
        }
        if (bytes.isEmpty() || bytes.size > PreviewConstants.MAX_BYTES) {
            throw PreviewLoadException(StorageError())
        }
        return bytes
    }

    class Factory(
        private val disk: PreviewDiskCache,
        private val access: PreviewAccess,
        private val ioDispatcher: CoroutineDispatcher,
    ) : Fetcher.Factory<ResolvedPreview> {
        override fun create(data: ResolvedPreview, options: Options, imageLoader: ImageLoader): Fetcher =
            PreviewFetcher(data, options, disk, access, ioDispatcher)
    }
}
