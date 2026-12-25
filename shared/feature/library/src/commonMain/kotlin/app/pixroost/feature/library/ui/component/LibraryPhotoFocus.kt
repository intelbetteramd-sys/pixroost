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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import app.pixroost.feature.library.ui.model.LibraryPhotoNavigation

/** A new observer temporarily disables both arrows. Restore keyboard focus when its answer arrives. */
internal class LibraryPhotoFocus {
    val close = FocusRequester()
    private val previous = FocusRequester()
    private val next = FocusRequester()
    private var arrow: FocusRequester? = null
    private var inside by mutableStateOf(false)

    fun arrowButton(forward: Boolean): Modifier {
        val requester = if (forward) next else previous
        return Modifier.focusRequester(requester).onFocusChanged { if (it.isFocused) arrow = requester }
    }

    @Composable
    fun group(navigation: LibraryPhotoNavigation, detailsOpen: Boolean): Modifier {
        LaunchedEffect(inside, navigation.pending, detailsOpen) {
            if (!inside && !navigation.pending && !detailsOpen) {
                withFrameNanos { }
                val target = when {
                    arrow == next && navigation.next != null -> next
                    arrow == previous && navigation.previous != null -> previous
                    else -> close
                }
                if (!inside) target.requestFocus()
            }
        }
        return Modifier.onFocusChanged { inside = it.hasFocus }.focusGroup()
    }
}
