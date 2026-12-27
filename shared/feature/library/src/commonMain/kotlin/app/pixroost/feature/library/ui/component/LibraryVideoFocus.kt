package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged

internal class LibraryVideoFocus {
    val close = FocusRequester()
    val where = FocusRequester()
    private var inside by mutableStateOf(false)
    private var returning by mutableStateOf(false)

    @Composable
    fun group(detailsOpen: Boolean): Modifier {
        LaunchedEffect(detailsOpen, inside) {
            if (detailsOpen) {
                returning = true
            } else if (returning || !inside) {
                withFrameNanos { }
                if (returning) where.requestFocus() else close.requestFocus()
                returning = false
            }
        }
        return Modifier.onFocusChanged { inside = it.hasFocus }.focusGroup()
    }
}
