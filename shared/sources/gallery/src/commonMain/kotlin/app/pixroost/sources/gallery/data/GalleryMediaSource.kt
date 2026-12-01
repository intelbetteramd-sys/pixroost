package app.pixroost.sources.gallery.data

import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.core.result.AppError
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.InvalidCursorError
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.core.result.appCatching
import app.pixroost.sources.api.domain.MediaSource
import app.pixroost.sources.api.domain.model.Capability
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SourceQuota
import app.pixroost.sources.api.domain.model.SyncCursor
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.RawSource
import kotlin.coroutines.cancellation.CancellationException

class GalleryMediaSource(
    override val id: Long,
    private val gateway: MediaStoreGateway,
    private val dispatchers: DispatcherProvider,
    knownVolumes: Set<String> = emptySet(),
) : MediaSource {
    init {
        require(id > 0) { "Source ID must be positive" }
    }

    override val kind: SourceKind = SourceKind.DEVICE_GALLERY
    override val capabilities: Set<Capability> get() = setOf(Capability.READ, Capability.DELTA)

    private val scanner = GalleryScanner(id, gateway)
    private val checkpointMutex = Mutex()
    private val checkpoints = linkedMapOf<SyncCursor, GalleryScanner.Checkpoint>()
    private val knownVolumeNames = knownVolumes.toMutableSet()

    override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> = flow {
        val context = currentCoroutineContext()
        context.ensureActive()
        val result = appCatching(::mapError) {
            val previous = cursor?.let {
                checkpointMutex.withLock { checkpoints[it] } ?: throw InvalidGalleryCursorException()
            }
            val known = checkpointMutex.withLock { knownVolumeNames.toSet() }
            val scan = withContext(dispatchers.io) { scanner.scan(previous, known) }
            checkpointMutex.withLock {
                context.ensureActive()
                check(
                    scan.batch.coverage != InventoryCoverage.COMPLETE || scan.volumeNames.containsAll(knownVolumeNames),
                ) {
                    "The scan does not cover all currently known volumes"
                }
                knownVolumeNames.addAll(scan.volumeNames)
                val next = scan.batch.nextCursor
                if (next != null && scan.checkpoint != null) {
                    checkpoints[next] = scan.checkpoint
                    if (checkpoints.size > GalleryConstants.MAX_CHECKPOINTS) {
                        checkpoints.remove(checkpoints.keys.first())
                    }
                }
            }
            scan.batch
        }
        emit(result)
    }

    override suspend fun quota(): AppResult<SourceQuota?> {
        currentCoroutineContext().ensureActive()
        return AppResult.Success(null)
    }

    override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): AppResult<ByteArray> {
        currentCoroutineContext().ensureActive()
        require(sizePx > 0) { "Thumbnail size must be positive" }
        return AppResult.Failure(UnsupportedOperationError())
    }

    override suspend fun open(ref: RemoteRef): AppResult<RawSource> {
        currentCoroutineContext().ensureActive()
        if (ref.sourceId != id) return AppResult.Failure(NotFoundError())

        // Keep ownership here until withContext successfully dispatches the result back to the caller.
        var opened: RawSource? = null
        try {
            val result = appCatching(::mapError) {
                val stream = withContext(dispatchers.io) {
                    val current = gateway.find(ref)?.takeIf { matches(ref, it.ref) } ?: throw GalleryMissingException()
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
