package app.pixroost.designsystem.ui.component

import androidx.compose.ui.graphics.Color
import app.pixroost.designsystem.theme.PixroostColors
import app.pixroost.designsystem.ui.model.StatusBadgeTone

internal class StatusBadgePalette(val background: Color, val foreground: Color, val outlined: Boolean = false) {
    companion object {
        fun from(tone: StatusBadgeTone, colors: PixroostColors): StatusBadgePalette = when (tone) {
            StatusBadgeTone.Lamp -> StatusBadgePalette(colors.lampTint, colors.text)
            StatusBadgeTone.Tonal -> StatusBadgePalette(colors.tonal, colors.onTonal)
            StatusBadgeTone.Marked -> StatusBadgePalette(colors.primary, colors.onPrimary)
            StatusBadgeTone.Neutral -> StatusBadgePalette(Color.Transparent, colors.textSecondary, outlined = true)
            StatusBadgeTone.Better -> StatusBadgePalette(Color.Transparent, colors.text, outlined = true)
            StatusBadgeTone.Danger -> StatusBadgePalette(colors.dangerTint, colors.danger)
        }
    }
}
