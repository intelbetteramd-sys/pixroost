package app.pixroost.sources.gallery.data

import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.core.result.AppError
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.InvalidCursorError
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.sources.api.domain.OriginalSource
import app.pixroost.sources.api.domain.model.Capability
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.api.domain.model.SourceQuota
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.previews.domain.PreviewConstants
import app.pixroost.sources.previews.domain.PreviewSource
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.io.RawSource
import kotlin.coroutines.cancellation.CancellationException

class GalleryMediaSource(
    override val id: Long,
    private val gateway: MediaStoreGateway,
    private val dispatchers: DispatcherProvider,
    knownVolumes: Set<String> = emptySet(),
) : PreviewSource,
    OriginalSource {
    init {
        require(id > 0) { "Source ID must be positive" }
    }

    override val kind: SourceKind = SourceKind.DEVICE_GALLERY
    override suspend fun validateOriginal(ref: RemoteRef, maxBytes: Long): AppResult<RemoteRef> {
        require(maxBytes > 0)
        return validatePreview(ref)
    }

    override suspend fun openOriginal(ref: RemoteRef, maxBytes: Long): AppResult<RawSource> {
        require(maxBytes > 0)
        return open(ref)
    }
    override val capabilities: Set<Capability> get() = setOf(Capability.READ, Capability.DELTA, Capability.THUMBNAILS)

    private val scanner = GalleryScanner(id, gateway)
    private val checkpoints = GalleryCheckpoints(id, knownVolumes)

    /** Persist this union after a scan so a disconnected volume remains known after process recreation. */
    suspend fun knownVolumes(): Set<String> = checkpoints.knownVolumes()

    override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> = flow {
        currentCoroutineContext().ensureActive()
        val result = appCatching(::mapError) {
            val previous = cursor?.let { checkpoints.previous(it) }
            val scan = withContext(dispatchers.io) { scanner.scan(previous, checkpoints.knownVolumes()) }
            checkpoints.begin(scan)
            scan
        }
        when (result) {
            is AppResult.Failure -> emit(result)

            is AppResult.Success -> {
                val scan = result.value
                scan.pages.emitTo(this) {
                    appCatching(::mapError) {
                        if (scan.pages.multiplePages) {
                            withContext(dispatchers.io) { scanner.verifyBoundary(scan.boundary) }
                        }
                        checkpoints.finish(scan)
                    }
                }
            }
        }
    }

    override suspend fun quota(): AppResult<SourceQuota?> {
        currentCoroutineContext().ensureActive()
        return AppResult.Success(null)
    }

    override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): AppResult<ByteArray> {
        currentCoroutineContext().ensureActive()
        require(sizePx > 0) { "Thumbnail size must be positive" }
        return appCatching(::mapError) {
            withContext(dispatchers.io) {
                val current = findCurrent(ref)
                val bytes = gateway.thumbnail(current.ref, sizePx.coerceAtMost(PreviewConstants.MAX_SIDE_PX))
                currentCoroutineContext().ensureActive()
                if (findCurrent(current.ref) != current) throw GalleryMissingException()
                check(bytes.isNotEmpty() && bytes.size <= PreviewConstants.MAX_BYTES) { "Invalid preview payload" }
                bytes
            }
        }
    }

    override suspend fun validatePreview(ref: RemoteRef): AppResult<RemoteRef> = appCatching(::mapError) {
        withContext(dispatchers.io) { findCurrent(ref).ref }
    }

    override suspend fun open(ref: RemoteRef): AppResult<RawSource> {
        currentCoroutineContext().ensureActive()
        if (ref.sourceId != id) return AppResult.Failure(NotFoundError())

        // Keep ownership here until withContext successfully dispatches the result back to the caller.
        var opened: RawSource? = null
        try {
            val result = appCatching(::mapError) {
                val stream = withContext(dispatchers.io) {
                    val current = findCurrent(ref)
                    currentCoroutineContext().ensureActive()
                    val raw = gateway.open(current.ref)
                    opened = raw
                    currentCoroutineContext().ensureActive()
                    if (gateway.find(current.ref) != current) throw GalleryMissingException()
                    raw
                }
                currentCoroutineContext().ensureActive()
                stream
            }
            if (result is AppResult.Success) opened = null
            return result
        } finally {
            opened?.let { stream ->
                withContext(NonCancellable) {
                    withContext(dispatchers.io) { appCatching { stream.close() } }
                }
            }
        }
    }

    private suspend fun findCurrent(ref: RemoteRef): SourceMedia {
        if (ref.sourceId != id) throw GalleryMissingException()
        return gateway.find(ref)?.takeIf { matches(ref, it.ref) } ?: throw GalleryMissingException()
    }

    private fun matches(requested: RemoteRef, current: RemoteRef): Boolean =
        requested.sourceId == current.sourceId && requested.key == current.key &&
            (requested.revision == null || requested.revision == current.revision)

    private fun mapError(error: Exception): AppError = when (error) {
        is CancellationException -> throw error
        is InvalidGalleryCursorException -> InvalidCursorError()
        is GalleryAccessException -> PermissionDeniedError()
        is GalleryMissingException -> NotFoundError()
        else -> StorageError()
    }
}
