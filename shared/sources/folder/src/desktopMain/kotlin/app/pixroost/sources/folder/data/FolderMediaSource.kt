package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.appCatching
import app.pixroost.sources.api.domain.OriginalSource
import app.pixroost.sources.api.domain.model.Capability
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SourceQuota
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import app.pixroost.sources.previews.domain.PreviewConstants
import app.pixroost.sources.previews.domain.PreviewSource
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.RawSource
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.util.UUID

/** Read-only desktop source. Persist [attachedRootIdentity] with its index and supply it when recreating the source. */
class FolderMediaSource internal constructor(
    override val id: Long,
    private val files: FolderFiles,
    private val dispatchers: DispatcherProvider,
    private val watcher: FolderWatcher?,
    private val expectedRootIdentity: String? = null,
) : PreviewSource,
    OriginalSource {
    constructor(id: Long, root: Path, dispatchers: DispatcherProvider, expectedRootIdentity: String? = null) : this(
        id,
        NioFolderFiles(id, root),
        dispatchers,
        FolderWatcher(root, dispatchers),
        expectedRootIdentity,
    )

    companion object {
        /** Pin just the approved directory before the picker returns. Validate the entire path on I/O. */
        fun approvedDirectoryId(root: Path): String {
            val attributes = Files.readAttributes(root, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
            require(attributes.isDirectory && !attributes.isSymbolicLink && !attributes.isOther)
            return checkNotNull(FolderFileIdentity.read(root, attributes)?.takeIf { it.isNotBlank() })
        }

        /** Verify the selection and its ancestry without listing children. Call on the I/O dispatcher. */
        suspend fun selectedRootIdentity(root: Path): String {
            require(root.isAbsolute && root == root.normalize()) { "Folder root must be absolute and normalized" }
            val boundary = NioFolderBoundary(root, currentCoroutineContext())
            val identity = boundary.rootIdentity?.takeIf { it.isNotBlank() }
                ?: throw UnsupportedOperationException("Persistent folders require a stable directory ID")
            boundary.verifyRoot()
            return identity
        }
    }

    init {
        require(id > 0) { "Source ID must be positive" }
    }

    override val kind: SourceKind = SourceKind.LOCAL_FOLDER
    override val capabilities: Set<Capability>
        get() = setOf(Capability.READ, Capability.DELTA, Capability.HASH_SHA256, Capability.THUMBNAILS)

    val attachedRootIdentity: String?
        get() = rootIdentity.value

    private val rootIdentity = FolderRootIdentity(expectedRootIdentity)
    private val mutex = Mutex()
    private val checkpoints = linkedMapOf<SyncCursor, FolderSnapshot>()

    override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> = flow {
        val result = appCatching(FolderErrors::map) {
            currentCoroutineContext().ensureActive()
            val previous = cursor?.let { mutex.withLock { checkpoints[it] } }
            if (cursor != null && previous == null) {
                // The synchronizer discards an invalid cursor before retrying FULL. Keep it while the disk is absent.
                if (expectedRootIdentity != null) {
                    withContext(dispatchers.io) { rootIdentity.verify(files.rootIdentity()) }
                }
                throw InvalidFolderCursorException()
            }
            val snapshot = withContext(dispatchers.io) {
                files.scan { identity ->
                    if (expectedRootIdentity == null && previous != null && previous.rootIdentity != identity) {
                        throw InvalidFolderCursorException()
                    }
                    rootIdentity.verify(identity)
                }
            }
            val batch = batch(previous, snapshot)
            mutex.withLock {
                currentCoroutineContext().ensureActive()
                rootIdentity.attach(snapshot.rootIdentity)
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
    fun invalidations(): Flow<AppResult<Unit>> =
        checkNotNull(watcher) { "No folder watcher was configured" }.events(rootIdentity)

    /** Checks the configured root without enumerating media or reading original file contents. */
    suspend fun checkAvailability(): AppResult<Unit> = appCatching(FolderErrors::map) {
        withContext(dispatchers.io) {
            val identity = files.rootIdentity()
                ?: throw UnsupportedOperationException("Stable folder identity required")
            mutex.withLock { rootIdentity.verify(identity) }
        }
    }

    override suspend fun quota(): AppResult<SourceQuota?> {
        currentCoroutineContext().ensureActive()
        return AppResult.Success(null)
    }

    override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): AppResult<ByteArray> {
        currentCoroutineContext().ensureActive()
        require(sizePx > 0) { "Thumbnail size must be positive" }
        return withReadRoot(ref) { identity ->
            files.thumbnail(ref, sizePx.coerceAtMost(PreviewConstants.MAX_SIDE_PX), identity)
        }
    }

    override suspend fun validatePreview(ref: RemoteRef): AppResult<RemoteRef> =
        withReadRoot(ref) { identity -> files.validatePreview(ref, identity) }

    override suspend fun validateOriginal(ref: RemoteRef, maxBytes: Long): AppResult<RemoteRef> =
        withReadRoot(ref) { identity -> files.validateOriginal(ref, maxBytes, identity) }

    override suspend fun openOriginal(ref: RemoteRef, maxBytes: Long): AppResult<RawSource> {
        // The stream outlives the I/O context used to open it.
        val readerContext = currentCoroutineContext()
        var owned: RawSource? = null
        try {
            val result = withReadRoot(ref) { identity ->
                files.openOriginal(ref, maxBytes, identity, readerContext).also { owned = it }
            }
            if (result is AppResult.Success) owned = null
            return result
        } finally {
            owned?.let { stream ->
                withContext(NonCancellable + dispatchers.io) { appCatching { stream.close() } }
            }
        }
    }

    private suspend fun <T> withReadRoot(ref: RemoteRef, read: suspend (String) -> T): AppResult<T> {
        currentCoroutineContext().ensureActive()
        if (ref.sourceId != id) return AppResult.Failure(NotFoundError())
        return appCatching(FolderErrors::map) {
            withContext(dispatchers.io) {
                val identity = files.rootIdentity()
                    ?: throw UnsupportedOperationException("Media reads require a stable folder identity")
                mutex.withLock { rootIdentity.verify(identity) }
                val result = read(identity)
                check(files.rootIdentity() == identity) { "The folder changed while reading media" }
                currentCoroutineContext().ensureActive()
                mutex.withLock { rootIdentity.attach(identity) }
                result
            }
        }
    }

    override suspend fun open(ref: RemoteRef): AppResult<RawSource> {
        currentCoroutineContext().ensureActive()
        if (ref.sourceId != id) return AppResult.Failure(NotFoundError())
        var owned: RawSource? = null
        try {
            val result = appCatching(FolderErrors::map) {
                withContext(dispatchers.io) {
                    val identity = files.rootIdentity()
                    mutex.withLock { rootIdentity.verify(identity) }
                    val stream = files.open(ref, identity).also { owned = it }
                    check(files.rootIdentity() == identity) { "The folder changed while opening an original" }
                    mutex.withLock { rootIdentity.attach(identity) }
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
