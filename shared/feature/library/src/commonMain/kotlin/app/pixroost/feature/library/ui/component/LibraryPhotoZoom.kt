package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.IntSize
import kotlin.math.min

/** The unscaled frame is ContentScale.Fit. Translation is in viewport pixels from its centre. */
internal class LibraryPhotoZoom(private val image: IntSize) {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    private var viewport = IntSize.Zero
    private val centre get() = Offset(viewport.width / 2f, viewport.height / 2f)

    fun resize(size: IntSize) {
        val previousFit = fit()
        viewport = size
        offset = if (previousFit > 0f) clamp(offset * (fit() / previousFit)) else Offset.Zero
    }

    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }

    fun toggle(position: Offset) {
        if (scale > 1f) reset() else transform(LibraryPhotoConstants.DOUBLE_TAP_ZOOM, position)
    }

    fun step(increase: Boolean) {
        val steps = LibraryPhotoConstants.ZOOM_STEPS
        val target = if (increase) steps.firstOrNull { it > scale } else steps.lastOrNull { it < scale }
        if (target != null) applyScale(target, centre, Offset.Zero)
    }

    private fun fit() = min(viewport.width.toFloat() / image.width, viewport.height.toFloat() / image.height)

    private fun pan(x: Float, y: Float) {
        offset = clamp(offset + Offset(x * viewport.width, y * viewport.height) * LibraryPhotoConstants.PAN_STEP)
    }

    fun transform(factor: Float, pivot: Offset, pan: Offset = Offset.Zero) {
        if (!factor.isFinite() || factor <= 0f) return
        applyScale((scale * factor).coerceIn(1f, LibraryPhotoConstants.MAX_ZOOM), pivot, pan)
    }

    private fun applyScale(target: Float, pivot: Offset, pan: Offset) {
        val old = scale
        scale = target
        val relative = pivot - centre
        offset = clamp(relative + (offset - relative) * (scale / old) + pan)
    }

    fun move(key: Key): Boolean {
        when (key) {
            Key.DirectionLeft -> pan(1f, 0f)
            Key.DirectionRight -> pan(-1f, 0f)
            Key.DirectionUp -> pan(0f, 1f)
            Key.DirectionDown -> pan(0f, -1f)
            else -> return false
        }
        return true
    }

    private fun clamp(value: Offset): Offset {
        if (scale == 1f) return Offset.Zero
        val fit = fit()
        val dx = ((image.width * fit * scale - viewport.width) / 2f).coerceAtLeast(0f)
        val dy = ((image.height * fit * scale - viewport.height) / 2f).coerceAtLeast(0f)
        return Offset(
            if (dx == 0f) 0f else value.x.coerceIn(-dx, dx),
            if (dy == 0f) 0f else value.y.coerceIn(-dy, dy),
        )
    }
}
