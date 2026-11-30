package app.pixroost.designsystem.ui.component

import androidx.compose.ui.graphics.Color
import app.pixroost.designsystem.theme.PixroostColors

internal class MobileSwitchPaint(
    val track: Color,
    val thumb: Color,
    val check: Color,
    val outline: Color = Color.Transparent,
) {
    companion object {
        fun from(colors: PixroostColors, checked: Boolean, enabled: Boolean): MobileSwitchPaint {
            val disabledTrack = colors.text.copy(alpha = SwitchConstants.DISABLED_MOBILE_TRACK_ALPHA)
            val disabledContent = colors.text.copy(alpha = SwitchConstants.DISABLED_CONTENT_ALPHA)
            return when {
                enabled && checked -> MobileSwitchPaint(colors.primary, colors.onPrimary, colors.primary)
                enabled -> MobileSwitchPaint(colors.surface, colors.outline, Color.Transparent, colors.outline)
                checked -> MobileSwitchPaint(disabledTrack, colors.surface, disabledContent)
                else -> MobileSwitchPaint(Color.Transparent, disabledContent, Color.Transparent, disabledTrack)
            }
        }
    }
}
