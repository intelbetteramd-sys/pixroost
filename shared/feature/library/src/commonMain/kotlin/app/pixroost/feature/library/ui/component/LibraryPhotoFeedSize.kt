package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize

/** Avoids repeatedly rounding the hidden grid's anchor into new rows as viewer panes change width. */
@Composable
internal fun rememberLibraryPhotoFeedSize(opened: Boolean, current: DpSize): DpSize {
    var closedSize by remember { mutableStateOf(current) }
    SideEffect { if (!opened) closedSize = current }
    return if (opened) closedSize else current
}
