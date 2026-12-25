package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap

@Composable
internal fun LibraryZoomIcon(plus: Boolean, modifier: Modifier = Modifier) {
    val ink = LocalContentColor.current
    Canvas(modifier) {
        val stroke = LibraryDetailsConstants.ICON_STROKE.toPx()
        val length = size.minDimension * 2f / LibraryPhotoConstants.ICON_DIVISOR
        val horizontal = Offset(length, 0f)
        val vertical = Offset(0f, length)
        drawLine(ink, center - horizontal, center + horizontal, stroke, StrokeCap.Round)
        if (plus) drawLine(ink, center - vertical, center + vertical, stroke, StrokeCap.Round)
    }
}
