package app.pixroost.android.library.video

import android.view.TextureView
import app.pixroost.feature.library.ui.model.LibraryVideoState

/** All calls, including close, run on the same main looper. */
internal interface VideoEngine : AutoCloseable {
    val decoderFailed: Boolean get() = false
    fun attach(view: TextureView)
    fun detach(view: TextureView)
    fun snapshot(previous: LibraryVideoState): LibraryVideoState
    fun toggle()
    fun pause()
    fun seek(positionMs: Long)
}
