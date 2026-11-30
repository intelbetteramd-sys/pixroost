package app.pixroost.designsystem.ui.component

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

internal fun DrawScope.drawDesktopSwitchThumb(
    checked: Boolean,
    pressed: Boolean,
    width: Dp,
    height: Dp,
    color: Color,
) {
    // Hover holds the leading edge in place; pressing widens the on thumb toward the center.
    val inset = SwitchConstants.DesktopThumbInset.toPx()
    val onEdgeWidth = if (pressed) width else SwitchConstants.DesktopThumb
    val start = if (checked) size.width - inset - onEdgeWidth.toPx() else inset
    val widthPx = width.toPx()
    val heightPx = height.toPx()
    val x = if (layoutDirection == LayoutDirection.Ltr) start else size.width - start - widthPx
    drawOval(
        color = color,
        topLeft = Offset(x, (size.height - heightPx) / 2),
        size = Size(widthPx, heightPx),
    )
}
