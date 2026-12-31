package app.pixroost.desktop.firstrun.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.onFocusedBoundsChanged
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned

/** When the viewport shrinks a control may still fit while its external focus ring is clipped. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.keepSetupFocus(scroll: ScrollState, margin: Float): Modifier {
    var viewport by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var focused by remember { mutableStateOf<LayoutCoordinates?>(null) }
    LaunchedEffect(scroll.viewportSize, focused, viewport) {
        withFrameNanos { }
        val outer = viewport?.takeIf { it.isAttached } ?: return@LaunchedEffect
        val child = focused?.takeIf { it.isAttached } ?: return@LaunchedEffect
        val rect = outer.localBoundingBoxOf(child, clipBounds = false)
        val bottom = outer.size.height - margin
        if (rect.height + margin <= bottom) {
            when {
                rect.top < margin -> scroll.scrollBy(rect.top - margin)
                rect.bottom > bottom -> scroll.scrollBy(rect.bottom - bottom)
            }
        }
    }
    return onGloballyPositioned { viewport = it }.onFocusedBoundsChanged { focused = it }
}
