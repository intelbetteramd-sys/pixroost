package app.pixroost.designsystem.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Decorative pictogram; the adjacent status text conveys its meaning. */
@Composable
internal fun ArchiveStatusIcon(path: String, color: Color) {
    SourceMarkIcon(pathData = path, color = color, thumbnail = false)
}
