package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap

@Composable
internal fun LibraryPhotoChevron(next: Boolean) {
    val ink = LocalContentColor.current
    Canvas(Modifier) {
        val stroke = LibraryDetailsConstants.ICON_STROKE.toPx()
        val rise = size.minDimension / LibraryPhotoConstants.ICON_DIVISOR
        val run = if (next) rise else -rise
        val tip = center + Offset(run, 0f)
        drawLine(ink, center + Offset(-run, -(2f * rise)), tip, stroke, StrokeCap.Round)
        drawLine(ink, center + Offset(-run, 2f * rise), tip, stroke, StrokeCap.Round)
    }
}
