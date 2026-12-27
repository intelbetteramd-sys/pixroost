package app.pixroost.android.library.video

import android.os.ParcelFileDescriptor
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.appCatching
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import app.pixroost.feature.library.ui.model.LibraryVideoState
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.library.domain.model.LibraryOriginal
import app.pixroost.sources.api.domain.model.MediaType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Activity-scoped, confined to the main looper. Neither a surface nor a playing engine survives onPause. */
internal class VideoSession(
    private val source: VideoSource,
    private val scope: CoroutineScope,
    io: CoroutineDispatcher,
    createEngine: (ParcelFileDescriptor, Boolean) -> VideoEngine,
) {
    private val mutableState = MutableStateFlow(LibraryVideoState())
    val state = mutableState.asStateFlow()
    private val output = VideoOutput(source, io, createEngine, mutableState)
    val engine = output.engine
    private var foreground = false
    private var observation: Job? = null
    private var previous: LibraryOriginal? = null

    fun open(item: LibraryItem) {
        require(item.type == MediaType.VIDEO)
        previous = null
        select(item)
    }

    fun close() {
        previous = null
        select(null)
    }

    fun setForeground(active: Boolean) {
        if (foreground == active) return
        foreground = active
        val current = state.value
        if (current.selectedItem != null) select(current.selectedItem, current.positionMs)
    }

    fun retry() {
        val current = state.value
        current.selectedItem?.let { select(it, current.positionMs) }
    }

    fun recheck() {
        if (!foreground || state.value.selectedItem == null) return
        if (source.accessFailure() != null) retry() else output.invalidate()
    }

    fun toggle() = control { this.toggle() }

    fun pause() = control { this.pause() }

    fun seek(positionMs: Long) = control { this.seek(positionMs) }

    private fun control(action: VideoEngine.() -> Unit) {
        val current = engine.value ?: return
        if (source.accessFailure() != null) {
            retry()
        } else {
            current.action()
            mutableState.value = current.snapshot(state.value)
        }
    }

    private fun select(item: LibraryItem?, position: Long = 0L) {
        observation?.cancel()
        observation = null
        output.release()
        val failure = if (item != null && foreground) source.accessFailure() else null
        mutableState.value = LibraryVideoState(
            selectedItem = item,
            loading = item != null && failure == null,
            positionMs = position,
            failure = failure,
        )
        if (item != null && foreground && failure == null) {
            observation = scope.launch {
                val result = appCatching {
                    source.observe(item.assetId).collectLatest { original ->
                        currentCoroutineContext().ensureActive()
                        playSelection(item, original)
                    }
                }
                currentCoroutineContext().ensureActive()
                if (result is AppResult.Failure) {
                    mutableState.value = LibraryVideoState(selectedItem = item, failure = LibraryVideoFailure.PLAYBACK)
                }
            }
        }
    }

    private suspend fun playSelection(item: LibraryItem, original: LibraryOriginal?) {
        val loading = LibraryVideoState(selectedItem = item, loading = true)
        if (original == null || original.assetId != item.assetId || original.type != MediaType.VIDEO) {
            mutableState.value = loading.copy(loading = false, failure = LibraryVideoFailure.MISSING)
            return
        }
        val position = if (previous?.ref == original.ref) state.value.positionMs else 0L
        previous = original
        val preparing = loading.copy(fileName = original.fileName, positionMs = position)
        mutableState.value = preparing
        if (output.prepare(original, position, preferSoftware = false)) {
            currentCoroutineContext().ensureActive()
            // A device may advertise support and then fail on the first frame. Retry once, still paused.
            mutableState.value = preparing
            output.prepare(original, position, preferSoftware = true)
        }
    }
}
