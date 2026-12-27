package app.pixroost.android.library.video

import android.os.ParcelFileDescriptor
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.appCatching
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import app.pixroost.feature.library.ui.model.LibraryVideoState
import app.pixroost.library.domain.model.LibraryOriginal
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Transfers an open descriptor from IO to a single main-thread player, including prompt cancellation. */
internal class VideoOutput(
    private val source: VideoSource,
    private val io: CoroutineDispatcher,
    private val createEngine: (ParcelFileDescriptor, Boolean) -> VideoEngine,
    private val state: MutableStateFlow<LibraryVideoState>,
) {
    private val output = MutableStateFlow<VideoEngine?>(null)
    val engine = output.asStateFlow()
    private val monitor = VideoMonitor(source, io)
    private var lease: VideoLease? = null

    fun invalidate() = monitor.invalidate()

    fun release() {
        output.value = null
        val current = lease
        lease = null
        current?.close()
    }

    /** Return true only when retrying a failed platform decoder could help. */
    suspend fun prepare(original: LibraryOriginal, position: Long, preferSoftware: Boolean): Boolean {
        var owned: ParcelFileDescriptor? = null
        var opened: VideoLease? = null
        try {
            val result = withContext(io) {
                source.open(original).also { if (it is AppResult.Success) owned = it.value }
            }
            val blocked = source.accessFailure()
            val failure = when {
                blocked != null -> blocked
                result is AppResult.Failure -> GalleryVideoSource.failure(result.error)
                else -> null
            }
            if (failure != null) {
                state.value = LibraryVideoState(selectedItem = state.value.selectedItem, failure = failure)
                return false
            }
            val descriptor = checkNotNull(owned)
            val player = createEngine(descriptor, preferSoftware)
            opened = VideoLease(player, descriptor)
            owned = null
            lease = opened
            output.value = player
            monitor.run(original, player, state, position)
            return state.value.failure == LibraryVideoFailure.PLAYBACK && player.decoderFailed && !preferSoftware
        } finally {
            if (opened != null && lease === opened) release()
            owned?.let { appCatching { it.close() } }
        }
    }
}
