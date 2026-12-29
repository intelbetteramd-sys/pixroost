package app.pixroost.desktop.video

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.core.result.appCatching
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import app.pixroost.feature.library.ui.model.LibraryVideoState
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.sources.api.domain.model.MediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** The selection is cheap to change on the UI thread. All file, decoder and device work belongs to the IO scope. */
internal class DesktopVideoController(scope: CoroutineScope, private val source: DesktopVideoSource?) {
    private val selected = MutableStateFlow<Selection?>(null)
    private val mutableState = MutableStateFlow(LibraryVideoState())
    private val mutableFrame = MutableStateFlow<VideoSurface?>(null)
    val state = mutableState.asStateFlow()
    val frame = mutableFrame.asStateFlow()
    val available = source != null

    init {
        if (source != null) {
            scope.launch {
                try {
                    selected.collectLatest { request ->
                        if (request != null) observe(source, request)
                    }
                } finally {
                    close()
                }
            }
        }
    }

    @Synchronized
    fun open(item: LibraryItem) {
        require(item.type == MediaType.VIDEO && available)
        clearFrame()
        mutableState.value = LibraryVideoState(selectedItem = item, loading = true)
        selected.value = Selection(item)
    }

    @Synchronized
    fun close(): Boolean {
        if (selected.value == null) return false
        selected.value = null
        clearFrame()
        mutableState.value = LibraryVideoState()
        return true
    }

    private fun clearFrame() {
        val old = mutableFrame.value
        mutableFrame.value = null
        old?.close()
    }

    @Synchronized
    fun retry() {
        val current = mutableState.value
        if (current.failure != null) current.selectedItem?.let(::open)
    }

    @Synchronized
    fun toggle() {
        val request = selected.value ?: return
        val current = state.value
        if (current.failure != null || current.loading) return
        request.play = !(request.play ?: current.playing)
    }

    @Synchronized
    fun pause() {
        selected.value?.play = false
    }

    @Synchronized
    fun seek(positionMs: Long) {
        val current = state.value
        val total = current.durationMs ?: return
        if (!current.seekable || current.loading || current.failure != null) return
        selected.value?.seek = positionMs.coerceIn(0, total - 1)
    }

    private suspend fun observe(source: DesktopVideoSource, request: Selection) {
        val result = appCatching(::StorageError) {
            source.withOriginal(request.item.assetId) { session, name ->
                request.name = name
                val buffer = VideoFrameBuffer()
                session.preview()
                while (true) {
                    currentCoroutineContext().ensureActive()
                    if (!update(request, session, buffer)) break
                    delay(if (state.value.playing || state.value.loading) ACTIVE_MS else IDLE_MS)
                }
                if (session.accessLost()) LibraryVideoFailure.MISSING else LibraryVideoFailure.PLAYBACK
            }
        }
        currentCoroutineContext().ensureActive()
        val failure = when (val error = (result as? AppResult.Success)?.value) {
            is AppResult.Success -> error.value

            is AppResult.Failure -> when (error.error) {
                is NotFoundError, is PermissionDeniedError -> LibraryVideoFailure.MISSING
                is UnsupportedOperationError -> LibraryVideoFailure.UNSUPPORTED
                else -> LibraryVideoFailure.PLAYBACK
            }

            else -> LibraryVideoFailure.PLAYBACK
        }
        synchronized(this) {
            if (selected.value === request) {
                clearFrame()
                mutableState.value = LibraryVideoState(request.item, request.name, failure = failure)
            }
        }
    }

    private fun update(request: Selection, session: DesktopVideo, buffer: VideoFrameBuffer): Boolean {
        val (play, seek) = synchronized(this) {
            if (selected.value !== request) return false
            request.take()
        }
        if (play == false) {
            session.pause()
            if (seek == null) session.preview()
        }
        if (seek != null) {
            session.seek(seek)
            if (play != true) session.preview()
        }
        if (play == true) session.play()
        val snapshot = session.snapshot()
        val changed = snapshot.frames != request.lastFrame
        val picture = if (changed) buffer.capture(session) else null
        return publish(request, session, snapshot, picture, seek != null || (play == true && state.value.ended))
    }

    @Synchronized
    private fun publish(
        request: Selection,
        session: DesktopVideo,
        snapshot: DesktopVideo.Snapshot,
        picture: ImageBitmap?,
        reset: Boolean,
    ): Boolean {
        val latest = session.snapshot().state
        if (selected.value !== request || latest == DesktopVideo.State.CLOSED ||
            latest == DesktopVideo.State.FAILED
        ) {
            picture?.asSkiaBitmap()?.close()
            return false
        }
        val mode = snapshot.state
        if (reset) clearFrame()
        if (picture != null) {
            val surface = mutableFrame.value
            if (surface == null) mutableFrame.value = VideoSurface(picture) else surface.present(picture)
            request.lastFrame = snapshot.frames
        }
        val ratio = mutableFrame.value?.let { it.intrinsicSize.width / it.intrinsicSize.height }
        mutableState.value = LibraryVideoState(
            selectedItem = request.item,
            fileName = request.name,
            loading = mode == DesktopVideo.State.STARTING,
            playing = mode == DesktopVideo.State.PLAYING,
            ended = mode == DesktopVideo.State.ENDED,
            positionMs = snapshot.positionMs,
            durationMs = snapshot.durationMs,
            seekable = true,
            aspectRatio = ratio,
        )
        return true
    }

    // Conflate repeated seeks without losing a simultaneous pause request.
    private class Selection(val item: LibraryItem) {
        var name: String? = null
        var lastFrame = 0L
        var play: Boolean? = null
        var seek: Long? = null

        fun take(): Pair<Boolean?, Long?> {
            val command = play to seek
            play = null
            seek = null
            return command
        }
    }

    private companion object {
        const val ACTIVE_MS = 16L
        const val IDLE_MS = 80L
    }
}
