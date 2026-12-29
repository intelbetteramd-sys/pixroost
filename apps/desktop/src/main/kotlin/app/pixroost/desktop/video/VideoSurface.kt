package app.pixroost.desktop.video

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/** Holds the current immutable Skia bitmap only. The draw call borrows it under the same lock as replacement. */
internal class VideoSurface(initial: ImageBitmap) :
    Painter(),
    AutoCloseable {
    private val width = initial.width
    private val height = initial.height
    override val intrinsicSize = Size(width.toFloat(), height.toFloat())
    private var current: ImageBitmap? = initial
    private val revision = mutableLongStateOf(0)

    fun present(next: ImageBitmap) {
        require(next.width == width && next.height == height)
        val previous = synchronized(this) {
            val old = checkNotNull(current)
            if (next === old) return
            current = next
            old
        }
        previous.asSkiaBitmap().close()
        revision.longValue++
    }

    @Synchronized
    fun withFrame(block: (ImageBitmap) -> Unit) {
        current?.let(block)
    }

    override fun DrawScope.onDraw() {
        // Only the revision enters Compose snapshots. A stale draw always samples the latest live pixels.
        revision.longValue
        withFrame { drawImage(it, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())) }
    }

    override fun close() {
        val old = synchronized(this) { current.also { current = null } }
        old?.asSkiaBitmap()?.close()
    }
}
