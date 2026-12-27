package app.pixroost.android.library.video

import android.view.TextureView
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import app.pixroost.feature.library.ui.model.LibraryVideoState

internal class TestVideoEngine : VideoEngine {
    override var decoderFailed = false
    var running = false
    var ended = false
    var position = 0L
    var failure: LibraryVideoFailure? = null
    var released = 0

    override fun attach(view: TextureView) = Unit
    override fun detach(view: TextureView) = Unit

    override fun snapshot(previous: LibraryVideoState) = previous.copy(
        loading = false,
        playing = running,
        positionMs = position,
        durationMs = 20_000L,
        ended = ended,
        seekable = true,
        failure = failure,
    )

    override fun toggle() {
        if (ended) {
            ended = false
            position = 0
        }
        running = !running
    }

    override fun pause() {
        running = false
    }

    override fun seek(positionMs: Long) {
        position = positionMs
    }

    override fun close() {
        running = false
        released++
    }
}
