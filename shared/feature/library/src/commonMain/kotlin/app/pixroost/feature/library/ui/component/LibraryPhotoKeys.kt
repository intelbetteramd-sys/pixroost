package app.pixroost.feature.library.ui.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

internal fun Modifier.libraryPhotoKeys(zoom: LibraryPhotoZoom?): Modifier = onPreviewKeyEvent { event ->
    val shortcut = event.isCtrlPressed || event.isAltPressed || event.isMetaPressed
    if (zoom == null || event.type != KeyEventType.KeyDown || shortcut) return@onPreviewKeyEvent false
    when (event.key) {
        Key.Plus, Key.Equals, Key.NumPadAdd -> zoom.step(true)
        Key.Minus, Key.NumPadSubtract -> zoom.step(false)
        Key.Zero, Key.NumPad0 -> zoom.reset()
        else -> return@onPreviewKeyEvent zoom.scale > 1f && zoom.move(event.key)
    }
    true
}
