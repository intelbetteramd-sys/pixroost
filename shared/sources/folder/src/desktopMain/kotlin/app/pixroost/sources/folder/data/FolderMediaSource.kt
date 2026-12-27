package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.appCatching
import app.pixroost.sources.api.data.CheckpointHistory
import app.pixroost.sources.api.domain.OriginalSource
import app.pixroost.sources.api.domain.model.Capability
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SourceQuota
import app.pixroost.sources.api.domain.model.SyncCursor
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

/** Read-only desktop source. Persist [attachedRootIdentity] with its index and supply it when recreating the source. */
@Suppress("TooManyFunctions") // One attachment owns all source capabilities, including positional video access.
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
    private val checkpoints = CheckpointHistory<FolderSnapshot>(id)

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
            val scan = withContext(dispatchers.io) {
                val snapshot = files.scan { identity ->
                    if (expectedRootIdentity == null && previous != null && previous.rootIdentity != identity) {
                        throw InvalidFolderCursorException()
                    }
                    rootIdentity.verify(identity)
                }
                FolderScan(id, previous, snapshot)
            }
            mutex.withLock {
                currentCoroutineContext().ensureActive()
                rootIdentity.attach(scan.rootIdentity)
            }
            scan
        }
        when (result) {
            is AppResult.Failure -> emit(result)

            is AppResult.Success -> {
                val scan = result.value
                scan.pages.emitTo(this) { finishScan(scan) }
            }
        }
    }

    private suspend fun finishScan(scan: FolderScan): AppResult<SyncCursor?> = appCatching(FolderErrors::map) {
        if (scan.pages.multiplePages) {
            withContext(dispatchers.io) { rootIdentity.verify(files.rootIdentity()) }
        }
        mutex.withLock {
            currentCoroutineContext().ensureActive()
            scan.checkpoint?.let { checkpoints.remember(it, it.items.size) }
        }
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

    /** Owns the video until [use] returns. An unattached source must never pin a root from a playback request. */
    suspend fun <T> withVideo(ref: RemoteRef, use: suspend (FolderVideo) -> T): AppResult<T> {
        currentCoroutineContext().ensureActive()
        val identity = attachedRootIdentity
        if (ref.sourceId != id || ref.revision.isNullOrBlank() || identity.isNullOrBlank()) {
            return AppResult.Failure(NotFoundError())
        }
        return appCatching(FolderErrors::map) {
            withContext(dispatchers.io) { files.withVideo(ref, identity, use) }
        }
    }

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
}
