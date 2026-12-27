package app.pixroost.android.library.video

import app.pixroost.feature.library.ui.model.LibraryVideoState
import app.pixroost.library.domain.model.LibraryOriginal
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeSource

/** Check permissions even for a fully buffered video. Provider changes also wake the monitor immediately. */
internal class VideoMonitor(private val source: VideoSource, private val io: CoroutineDispatcher) {
    private val changes = Channel<Unit>(Channel.CONFLATED)

    fun invalidate() {
        changes.trySend(Unit)
    }

    suspend fun run(
        original: LibraryOriginal,
        player: VideoEngine,
        state: MutableStateFlow<LibraryVideoState>,
        resumeAt: Long,
    ) {
        var restore = resumeAt
        var checked = TimeSource.Monotonic.markNow()
        var changed = false
        while (true) {
            currentCoroutineContext().ensureActive()
            val verify = changed || checked.elapsedNow().inWholeMilliseconds >= VideoConstants.VALIDATION_MS
            val access = source.accessFailure() ?: if (verify) withContext(io) { source.validate(original) } else null
            if (verify) checked = TimeSource.Monotonic.markNow()
            currentCoroutineContext().ensureActive()
            var next = player.snapshot(state.value)
            val failure = access ?: next.failure
            if (failure != null) {
                state.value = LibraryVideoState(selectedItem = next.selectedItem, failure = failure)
                return
            }
            if (restore > 0 && !next.loading) {
                if (next.seekable) {
                    player.seek(restore)
                    next = player.snapshot(next)
                }
                restore = 0
            }
            state.value = if (restore > 0) next.copy(positionMs = restore) else next
            changed = withTimeoutOrNull(VideoConstants.PROGRESS_MS) { changes.receive() } != null
        }
    }
}
