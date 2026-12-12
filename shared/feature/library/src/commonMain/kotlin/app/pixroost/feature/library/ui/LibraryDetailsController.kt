package app.pixroost.feature.library.ui

import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.errorOrNull
import app.pixroost.feature.library.data.LibraryDetailsDataSource
import app.pixroost.feature.library.ui.model.LibraryDetailsState
import app.pixroost.library.domain.model.LibraryItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Owns the live details selection. The caller cancels [scope] when disposing of the library runtime. */
class LibraryDetailsController(private val data: LibraryDetailsDataSource, private val scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(LibraryDetailsState())
    val state: StateFlow<LibraryDetailsState> = mutableState.asStateFlow()

    private val mutex = Mutex()
    private var generation = 0L
    private var observation: Job? = null

    /** Opens the details for an item and replaces any previous observation. */
    fun open(item: LibraryItem) {
        changeSelection { select(item) }
    }

    /** Closes the details and cancels observation of the selection. */
    fun close() {
        changeSelection { select(null) }
    }

    /** Starts a new read of the current selection after a failed or missing result. */
    fun retry() {
        changeSelection {
            val current = state.value
            if (current.error != null) select(current.selectedItem)
        }
    }

    private fun changeSelection(change: () -> Unit) {
        // Enter the lock in callback order even if the scope dispatches on multiple threads.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            mutex.withLock {
                ensureActive()
                change()
            }
        }
    }

    private fun select(item: LibraryItem?) {
        val token = ++generation
        observation?.cancel()
        mutableState.value = LibraryDetailsState(selectedItem = item, loading = item != null)
        observation = item?.let { scope.launch { observe(it, token) } }
    }

    private suspend fun observe(item: LibraryItem, token: Long) {
        val result = appCatching(::StorageError) {
            data.observeDetails(item.assetId).collect { details ->
                publish(
                    token,
                    LibraryDetailsState(
                        selectedItem = item,
                        details = details,
                        error = if (details == null) NotFoundError() else null,
                    ),
                )
            }
        }
        result.errorOrNull()?.let { error ->
            publish(token, LibraryDetailsState(selectedItem = item, error = error))
        }
    }

    private suspend fun publish(token: Long, next: LibraryDetailsState) {
        mutex.withLock {
            currentCoroutineContext().ensureActive()
            if (generation == token) mutableState.value = next
        }
    }
}
