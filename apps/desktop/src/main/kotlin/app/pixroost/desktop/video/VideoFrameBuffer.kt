package app.pixroost.desktop.video

import androidx.compose.ui.graphics.ImageBitmap

/** Confined to a single selection's IO coroutine. No mutable staging arrays cross into Compose. */
internal class VideoFrameBuffer {
    private var snapshot: DesktopVideo.Frame? = null
    private var packed: ByteArray? = null

    fun capture(session: DesktopVideo): ImageBitmap? {
        val frame = session.copyFrame(snapshot) ?: return null
        snapshot = frame
        val pixels = packed ?: ByteArray(frame.width * frame.height * Int.SIZE_BYTES).also { packed = it }
        return frame.toVideoBitmap(pixels)
    }
}
