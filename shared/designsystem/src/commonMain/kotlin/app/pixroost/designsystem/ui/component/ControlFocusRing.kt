package app.pixroost.designsystem.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun Modifier.controlFocusRing(shape: Shape, visible: Boolean): Modifier {
    val color = PixroostTokens.colors.focus
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    val width = if (desktop) ButtonConstants.DesktopFocusWidth else ButtonConstants.MobileFocusWidth
    return if (visible) {
        drawWithCache {
            val stroke = width.toPx()
            val offset = ButtonConstants.FocusGap.toPx() + stroke / 2
            val outlineSize = Size(size.width + offset * 2, size.height + offset * 2)
            val outline = shape.createOutline(outlineSize, layoutDirection, this)
            onDrawBehind {
                translate(left = -offset, top = -offset) {
                    drawOutline(outline, color, style = Stroke(stroke))
                }
            }
        }
    } else {
        this
    }
}
