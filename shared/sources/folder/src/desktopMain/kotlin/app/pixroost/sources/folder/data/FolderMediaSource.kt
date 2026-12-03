package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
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
import app.pixroost.sources.api.domain.model.SyncMode
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.RawSource
import java.nio.file.Path
import java.util.UUID

/** Read-only desktop source. Persist [attachedRootIdentity] with its index and supply it when recreating the source. */
class FolderMediaSource internal constructor(
    override val id: Long,
    private val files: FolderFiles,
    private val dispatchers: DispatcherProvider,
    private val watcher: FolderWatcher?,
    expectedRootIdentity: String? = null,
) : MediaSource {
    constructor(id: Long, root: Path, dispatchers: DispatcherProvider, expectedRootIdentity: String? = null) : this(
        id,
        NioFolderFiles(id, root),
        dispatchers,
        FolderWatcher(root, dispatchers),
        expectedRootIdentity,
    )

    init {
        require(id > 0) { "Source ID must be positive" }
    }

    override val kind: SourceKind = SourceKind.LOCAL_FOLDER
    override val capabilities: Set<Capability> get() = setOf(Capability.READ, Capability.DELTA, Capability.HASH_SHA256)

    @Volatile
    var attachedRootIdentity: String? = expectedRootIdentity
        private set

    private val mutex = Mutex()
    private val checkpoints = linkedMapOf<SyncCursor, FolderSnapshot>()

    override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> = flow {
        val result = appCatching(FolderErrors::map) {
            currentCoroutineContext().ensureActive()
            val previous = cursor?.let { mutex.withLock { checkpoints[it] } ?: throw InvalidFolderCursorException() }
            val snapshot = withContext(dispatchers.io) { files.scan() }
            val batch = batch(previous, snapshot)
            mutex.withLock {
                currentCoroutineContext().ensureActive()
                check(attachedRootIdentity == null || attachedRootIdentity == snapshot.rootIdentity) {
                    "The configured folder identity changed"
                }
                attachedRootIdentity = snapshot.rootIdentity
                batch.nextCursor?.let { next ->
                    checkpoints[next] = snapshot.copy(items = snapshot.items.toList())
                    if (checkpoints.size > FolderConstants.MAX_CHECKPOINTS) checkpoints.remove(checkpoints.keys.first())
                }
            }
            batch
        }
        emit(result)
    }

    /** A cold live stream of rescan hints, separate from finite changes(); cancellation releases its watcher. */
    fun invalidations(): Flow<AppResult<Unit>> = checkNotNull(watcher) { "No folder watcher was configured" }.events()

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
        var owned: RawSource? = null
        try {
            val result = appCatching(FolderErrors::map) {
                withContext(dispatchers.io) {
                    val identity = files.rootIdentity()
                    mutex.withLock {
                        check(attachedRootIdentity == null || attachedRootIdentity == identity) {
                            "The configured folder identity changed"
                        }
                    }
                    val stream = files.open(ref).also { owned = it }
                    check(files.rootIdentity() == identity) { "The folder changed while opening an original" }
                    mutex.withLock {
                        check(attachedRootIdentity == null || attachedRootIdentity == identity) {
                            "The configured folder identity changed"
                        }
                        attachedRootIdentity = identity
                    }
                    stream
                }
            }
            if (result is AppResult.Success) owned = null
            return result
        } finally {
            owned?.let { stream ->
                withContext(NonCancellable + dispatchers.io) { appCatching { stream.close() } }
            }
        }
    }

    private fun batch(previous: FolderSnapshot?, current: FolderSnapshot): ChangeBatch {
        if (previous != null && previous.rootIdentity != current.rootIdentity) throw InvalidFolderCursorException()
        val before = previous?.items.orEmpty().associateBy { it.ref.key }
        val after = current.items.associateBy { it.ref.key }
        check(after.size == current.items.size) { "A folder inventory contains duplicate keys" }
        check(current.items.all { it.ref.sourceId == id }) { "Folder items belong to another source" }
        val complete = current.rootIdentity != null && current.coverage == InventoryCoverage.COMPLETE
        val full = previous == null || !complete
        return ChangeBatch(
            sourceId = id,
            mode = if (full) SyncMode.FULL else SyncMode.DELTA,
            upserts = if (full) current.items else current.items.filter { before[it.ref.key] != it },
            removed = if (complete) before.filterKeys { it !in after }.values.map { it.ref } else emptyList(),
            nextCursor = if (complete) SyncCursor(id, UUID.randomUUID().toString()) else null,
            isComplete = true,
            coverage = if (complete) InventoryCoverage.COMPLETE else InventoryCoverage.ACCESSIBLE_ONLY,
        )
    }
}
