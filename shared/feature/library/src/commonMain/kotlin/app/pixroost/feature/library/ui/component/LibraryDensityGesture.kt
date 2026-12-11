package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/** Consumes a two-pointer pinch after the zoom threshold; one-pointer scrolling stays with the grid. */
@Composable
internal fun Modifier.libraryDensityGesture(enabled: Boolean, onZoom: (Boolean) -> Unit): Modifier {
    val zoom by rememberUpdatedState(onZoom)
    return if (!enabled) {
        this
    } else {
        pointerInput(enabled) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var scale = 1f
                var changed = false
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.count { it.pressed } >= 2) {
                        scale *= event.calculateZoom()
                        if (!changed && (
                                scale > LibraryGridConstants.PINCH_THRESHOLD ||
                                    scale < 1 / LibraryGridConstants.PINCH_THRESHOLD
                                )
                        ) {
                            zoom(scale > 1)
                            changed = true
                        }
                        if (changed) event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        }
    }
}
