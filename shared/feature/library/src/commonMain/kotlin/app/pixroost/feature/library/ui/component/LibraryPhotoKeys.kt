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
import app.pixroost.feature.library.ui.model.LibraryPhotoNavigation

internal fun Modifier.libraryPhotoKeys(zoom: LibraryPhotoZoom?, navigation: LibraryPhotoNavigation): Modifier =
    onPreviewKeyEvent { event ->
        val shortcut = event.isCtrlPressed || event.isAltPressed || event.isMetaPressed
        if (event.type != KeyEventType.KeyDown || shortcut) return@onPreviewKeyEvent false
        if (zoom == null || zoom.scale == 1f) {
            if (navigation.move(event.key)) return@onPreviewKeyEvent true
        }
        if (zoom == null) return@onPreviewKeyEvent false
        when (event.key) {
            Key.Plus, Key.Equals, Key.NumPadAdd -> zoom.step(true)
            Key.Minus, Key.NumPadSubtract -> zoom.step(false)
            Key.Zero, Key.NumPad0 -> zoom.reset()
            else -> return@onPreviewKeyEvent zoom.scale > 1f && zoom.move(event.key)
        }
        true
    }
