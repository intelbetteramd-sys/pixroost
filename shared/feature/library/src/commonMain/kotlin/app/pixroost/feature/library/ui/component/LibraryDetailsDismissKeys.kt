package app.pixroost.feature.library.ui.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/** A modal sheet owns its key focus, so dismissal must also be handled inside that owner. */
internal fun Modifier.libraryDetailsDismissKeys(opened: Boolean, onClose: () -> Unit): Modifier = onPreviewKeyEvent {
    if (opened && it.key == Key.Escape && it.type == KeyEventType.KeyUp) {
        onClose()
        true
    } else {
        false
    }
}
