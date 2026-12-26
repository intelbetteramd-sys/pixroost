package app.pixroost.app.library

import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.core.result.AppError
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.UnauthorizedError
import app.pixroost.core.result.appCatching
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.model.SourceStatus
import app.pixroost.library.data.LibraryRepository
import app.pixroost.sources.api.domain.MediaSource
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.previews.domain.PreviewSource
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/** One connection registry and one indexer for an opened database. The platform owns work and shutdown. */
class LibraryConnections(
    private val database: PixroostDatabase,
    private val dispatchers: DispatcherProvider,
    clock: Clock = Clock.System,
) {
    val repository = LibraryRepository(database, clock)
    private val connected = MutableStateFlow<Map<Long, PreviewSource>>(emptyMap())
    private val mutableState = MutableStateFlow(LibraryConnectionState())
    val state = mutableState.asStateFlow()
    private val mutex = Mutex()
    private val scanFailures = mutableMapOf<Long, AppError>()

    val resolver = PreviewSourceResolver { id ->
        val row = database.sourceDao().getById(id)
        connected.value[id]?.takeIf { row != null && row.status != SourceStatus.DISABLED }
    }

    suspend fun activate(source: PreviewSource) = mutex.withLock {
        require(database.sourceDao().getById(source.id) != null) { "Register the source before connecting it" }
        connected.update { it + (source.id to source) }
        mutableState.update { it.copy(connectedSources = connected.value.size, previewEpoch = it.previewEpoch + 1) }
    }

    fun reportError(error: AppError) {
        mutableState.update { it.copy(error = error, previewEpoch = it.previewEpoch + 1) }
    }

    /** Refreshes selected connections (all by default), retaining scan errors for untouched sources. */
    suspend fun refresh(
        sourceIds: Set<Long>? = null,
        beforeSource: (Long) -> Unit = {},
        beforePage: suspend (PreviewSource) -> Unit = {},
        afterScan: suspend (PreviewSource) -> Unit = {},
    ) = withContext(dispatchers.io) {
        mutex.withLock {
            if (sourceIds == null) scanFailures.clear() else scanFailures.keys.removeAll(sourceIds)
            mutableState.update {
                it.copy(
                    isSynchronizing = true,
                    error = scanFailures.values.firstOrNull(),
                    previewEpoch = it.previewEpoch + 1,
                )
            }
            try {
                for (source in connected.value.values.toList()) {
                    if (sourceIds != null && source.id !in sourceIds) continue
                    beforeSource(source.id)
                    val result = synchronize(source, beforePage, afterScan)
                    // A local operation may time out, but cancellation of this worker must stop the loop.
                    currentCoroutineContext().ensureActive()
                    when (result) {
                        is AppResult.Success -> Unit
                        is AppResult.Failure -> scanFailures[source.id] = result.error
                    }
                }
            } finally {
                mutableState.update {
                    it.copy(
                        isSynchronizing = false,
                        error = scanFailures.values.firstOrNull(),
                        connectedSources = connected.value.size,
                    )
                }
            }
        }
    }

    private suspend fun synchronize(
        source: PreviewSource,
        beforePage: suspend (PreviewSource) -> Unit,
        afterScan: suspend (PreviewSource) -> Unit,
    ): AppResult<Unit> = appCatching(::StorageError) {
        val dao = database.sourceDao()
        var status = SourceStatus.ERROR
        val completion: AppResult<Unit>
        // Include beginSync: cancellation can arrive after Room commits but before it returns.
        val result = try {
            if (dao.beginSync(source.id) == 0) {
                connected.update { it - source.id }
                return AppResult.Success(Unit)
            }
            val scanned = scan(source, beforePage, afterScan)
            currentCoroutineContext().ensureActive()
            status = statusFor(scanned)
            scanned
        } finally {
            completion = withContext(NonCancellable) {
                appCatching(::StorageError) { dao.finishSyncStatus(source.id, status) }
            }
        }
        currentCoroutineContext().ensureActive()
        val outcome = if (result is AppResult.Failure) result else completion
        if (outcome is AppResult.Failure) return outcome
    }

    private suspend fun scan(
        source: PreviewSource,
        beforePage: suspend (PreviewSource) -> Unit,
        afterScan: suspend (PreviewSource) -> Unit,
    ): AppResult<Unit> {
        // Persist identity/volume receipts before a page can publish indexed copies. A crash between
        // receipt and index writes is safe; the inverse could misinterpret a replacement as a deletion.
        val indexedSource = object : MediaSource by source {
            override fun changes(cursor: SyncCursor?) = source.changes(cursor).onEach { page ->
                if (page is AppResult.Success) beforePage(source)
            }
        }
        val result = repository.synchronize(indexedSource)
        currentCoroutineContext().ensureActive()
        val receipt = appCatching(::StorageError) { afterScan(source) }
        return if (result is AppResult.Failure) result else receipt
    }

    private fun statusFor(result: AppResult<Unit>): SourceStatus = when (result) {
        is AppResult.Success -> SourceStatus.OK

        is AppResult.Failure -> when (result.error) {
            is PermissionDeniedError, is UnauthorizedError -> SourceStatus.AUTH_REQUIRED
            else -> SourceStatus.ERROR
        }
    }
}
