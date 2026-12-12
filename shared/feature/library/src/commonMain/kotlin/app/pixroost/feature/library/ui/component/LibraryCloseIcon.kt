package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap

@Composable
internal fun LibraryCloseIcon(modifier: Modifier = Modifier) {
    val ink = LocalContentColor.current
    Canvas(modifier) {
        val start = size.minDimension / LibraryDetailsConstants.ICON_INSET_DIVISOR
        val end = size.minDimension - start
        drawLine(
            ink,
            Offset(start, start),
            Offset(end, end),
            strokeWidth = LibraryDetailsConstants.ICON_STROKE.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            ink,
            Offset(start, end),
            Offset(end, start),
            strokeWidth = LibraryDetailsConstants.ICON_STROKE.toPx(),
            cap = StrokeCap.Round,
        )
    }
}
