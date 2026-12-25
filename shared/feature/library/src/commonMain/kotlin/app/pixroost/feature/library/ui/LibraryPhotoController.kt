package app.pixroost.feature.library.ui

import androidx.compose.ui.graphics.ImageBitmap
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.errorOrNull
import app.pixroost.feature.library.ui.model.LibraryPhotoAccess
import app.pixroost.feature.library.ui.model.LibraryPhotoState
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.library.domain.model.LibraryOriginal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Retains only the current decoded image. Selection, access changes and closing cancel the previous read. */
class LibraryPhotoController(
    private val observeOriginal: (Long) -> Flow<LibraryOriginal?>,
    private val load: suspend (LibraryOriginal) -> AppResult<ImageBitmap>,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(LibraryPhotoState())
    val state = mutableState.asStateFlow()
    private val mutex = Mutex()
    private var generation = 0L
    private var observation: Job? = null

    fun open(item: LibraryItem, access: LibraryPhotoAccess, enabled: Boolean = true) =
        change { select(item, access, enabled) }

    fun close() = change { select(null, state.value.access) }

    fun retry(access: LibraryPhotoAccess) = change { select(state.value.selectedItem, access) }

    fun pause() = change {
        generation++
        observation?.cancel()
        observation = null
        mutableState.value = state.value.copy(original = null, image = null, loading = false, error = null)
    }

    fun updateAccess(access: LibraryPhotoAccess) = change {
        val selected = state.value.selectedItem
        if (state.value.access != access || (selected != null && observation == null)) select(selected, access)
    }

    private fun change(action: () -> Unit) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            mutex.withLock {
                ensureActive()
                action()
            }
        }
    }

    private fun select(item: LibraryItem?, access: LibraryPhotoAccess, enabled: Boolean = true) {
        val token = ++generation
        observation?.cancel()
        mutableState.value = LibraryPhotoState(selectedItem = item, loading = item != null && enabled, access = access)
        observation = item?.takeIf { enabled }?.let { scope.launch { observe(it, access, token) } }
    }

    private suspend fun observe(item: LibraryItem, access: LibraryPhotoAccess, token: Long) {
        val base = LibraryPhotoState(selectedItem = item, access = access)
        val result = appCatching(::StorageError) {
            observeOriginal(item.assetId).collectLatest { original ->
                if (original == null) {
                    publish(token, base.copy(error = NotFoundError()))
                } else {
                    val next = base.copy(original = original)
                    publish(token, next.copy(loading = true))
                    val loaded = load(original)
                    publish(
                        token,
                        when (loaded) {
                            is AppResult.Success -> next.copy(image = loaded.value)
                            is AppResult.Failure -> next.copy(error = loaded.error)
                        },
                    )
                }
            }
        }
        result.errorOrNull()?.let { publish(token, base.copy(error = it)) }
    }

    private suspend fun publish(token: Long, next: LibraryPhotoState) = mutex.withLock {
        currentCoroutineContext().ensureActive()
        if (token == generation) mutableState.value = next
    }
}
