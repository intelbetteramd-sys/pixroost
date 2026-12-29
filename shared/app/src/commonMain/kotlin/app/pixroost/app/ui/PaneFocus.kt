package app.pixroost.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/** A window may hide and show again without disposing the current navigation destination. */
class PaneFocus {
    private var current: FocusRequester? = null
    private var saved: FocusRequester? = null

    fun save() {
        saved = current
    }

    fun restore() {
        val target = saved
        saved = null
        target?.requestFocus()
    }

    @Composable
    internal fun track(): Modifier {
        val target = remember { FocusRequester() }
        DisposableEffect(target) {
            onDispose {
                if (current === target) current = null
                if (saved === target) saved = null
            }
        }
        return Modifier.focusRequester(target).onFocusChanged {
            if (it.isFocused) {
                current = target
            } else if (current === target) {
                current = null
            }
        }
    }
}
