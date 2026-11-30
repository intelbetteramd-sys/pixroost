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
import androidx.compose.ui.graphics.Color
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun DesktopSwitchTrack(checked: Boolean, enabled: Boolean, interactions: InteractionSource) {
    val focused by interactions.collectIsFocusedAsState()
    val hovered by interactions.collectIsHoveredAsState()
    val pressed by interactions.collectIsPressedAsState()
    val colors = PixroostTokens.colors
    val shape = PixroostTokens.shapes.round
    val trackFilled = enabled && checked
    val disabledColor = colors.text.copy(alpha = SwitchConstants.DISABLED_CONTENT_ALPHA)
    val outlineColor = if (enabled) colors.outline else disabledColor
    val thumbColor = if (trackFilled) colors.onPrimary else outlineColor
    val thumbHeight = if (enabled && hovered) SwitchConstants.DesktopHoveredThumb else SwitchConstants.DesktopThumb
    val thumbWidth = if (enabled && pressed) SwitchConstants.DesktopPressedThumbWidth else thumbHeight
    Canvas(
        Modifier
            .size(SwitchConstants.DesktopTrackWidth, SwitchConstants.DesktopTrackHeight)
            .controlFocusRing(shape, visible = enabled && focused)
            .background(if (trackFilled) colors.primary else Color.Transparent, shape)
            .then(
                if (trackFilled) Modifier else Modifier.border(SwitchConstants.DesktopTrackBorder, outlineColor, shape),
            ),
    ) {
        drawDesktopSwitchThumb(
            checked = checked,
            pressed = enabled && pressed,
            width = thumbWidth,
            height = thumbHeight,
            color = thumbColor,
        )
    }
}
