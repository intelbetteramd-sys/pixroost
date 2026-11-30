package app.pixroost.designsystem.ui.component

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

internal fun DrawScope.drawSwitchCheck(thumb: Offset, color: Color) {
    val checkSize = SwitchConstants.MobileCheckSize.toPx()
    val scale = checkSize / SwitchConstants.CHECK_VIEWBOX
    val left = thumb.x - checkSize / 2
    val top = thumb.y - checkSize / 2
    val path = Path().apply {
        moveTo(left + SwitchConstants.CHECK_START_X * scale, top + SwitchConstants.CHECK_START_Y * scale)
        lineTo(left + SwitchConstants.CHECK_MIDDLE_X * scale, top + SwitchConstants.CHECK_MIDDLE_Y * scale)
        lineTo(left + SwitchConstants.CHECK_END_X * scale, top + SwitchConstants.CHECK_END_Y * scale)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(SwitchConstants.CHECK_STROKE * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}
