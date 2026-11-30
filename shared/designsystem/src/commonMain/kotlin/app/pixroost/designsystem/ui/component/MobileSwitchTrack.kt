package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.LayoutDirection
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun MobileSwitchTrack(checked: Boolean, enabled: Boolean, interactions: InteractionSource) {
    val focused by interactions.collectIsFocusedAsState()
    val hovered by interactions.collectIsHoveredAsState()
    val pressed by interactions.collectIsPressedAsState()
    val colors = PixroostTokens.colors
    val shape = PixroostTokens.shapes.round
    val paint = MobileSwitchPaint.from(colors, checked, enabled)
    val thumbSize = when {
        enabled && pressed -> SwitchConstants.MobilePressedThumb
        checked -> SwitchConstants.MobileOnThumb
        else -> SwitchConstants.MobileOffThumb
    }
    val stateAlpha = mobileSwitchStateLayerAlpha(enabled, pressed, hovered)

    Canvas(
        Modifier
            .size(SwitchConstants.MobileTrackWidth, SwitchConstants.MobileTrackHeight)
            .controlFocusRing(shape, visible = enabled && focused)
            .background(paint.track, shape)
            .then(
                if (checked) {
                    Modifier
                } else {
                    Modifier.border(SwitchConstants.MobileTrackBorder, paint.outline, shape)
                },
            ),
    ) {
        val start = (if (checked) SwitchConstants.MobileOnCenter else SwitchConstants.MobileOffCenter).toPx()
        val thumb = Offset(if (layoutDirection == LayoutDirection.Ltr) start else size.width - start, center.y)
        if (stateAlpha > 0f) {
            drawCircle(colors.text.copy(alpha = stateAlpha), SwitchConstants.MobileStateLayerSize.toPx() / 2, thumb)
        }
        drawCircle(paint.thumb, thumbSize.toPx() / 2, thumb)
        if (checked) drawSwitchCheck(thumb, paint.check)
    }
}
