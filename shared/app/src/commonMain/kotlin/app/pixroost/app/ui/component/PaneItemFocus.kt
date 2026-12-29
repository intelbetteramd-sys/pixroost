package app.pixroost.app.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.zIndex
import app.pixroost.app.ui.PaneFocus
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.controlFocusRing

/** Draw above adjacent rows so their backgrounds cannot cover the external ring. */
@Composable
internal fun Modifier.paneItemFocus(paneFocus: PaneFocus?): Modifier {
    var focused by remember { mutableStateOf(false) }
    return then(paneFocus?.track() ?: Modifier)
        .onFocusChanged { focused = it.isFocused }
        .zIndex(if (focused) 1f else 0f)
        .controlFocusRing(PixroostTokens.shapes.button, focused)
}
