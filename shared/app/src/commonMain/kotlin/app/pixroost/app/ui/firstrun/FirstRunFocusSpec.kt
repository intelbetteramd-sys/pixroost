package app.pixroost.app.ui.firstrun

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec

/** Keep room for the external focus ring when a button scrolls into a short viewport. */
@OptIn(ExperimentalFoundationApi::class)
internal class FirstRunFocusSpec(private val margin: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val inset = margin.coerceAtMost(((containerSize - size) / 2).coerceAtLeast(0f))
        return super.calculateScrollDistance(offset - inset, size + 2 * inset, containerSize)
    }
}
