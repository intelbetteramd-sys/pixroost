package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Color
import app.pixroost.designsystem.theme.PixroostColors

internal enum class ButtonVariant {
    Primary,
    Tonal,
    Secondary,
    Danger,
    Link,
    Lamp,
    ;

    fun paint(colors: PixroostColors, desktop: Boolean, enabled: Boolean): ButtonPaint = if (enabled) {
        when (this) {
            Primary -> ButtonPaint(colors.onPrimary, colors.primary)
            Tonal -> ButtonPaint(colors.onTonal, colors.tonal)
            Secondary -> secondaryPaint(colors, desktop)
            Danger -> ButtonPaint(colors.onDanger, colors.danger)
            Link -> ButtonPaint(colors.primary)
            Lamp -> ButtonPaint(colors.onLamp, colors.lamp)
        }
    } else {
        disabledPaint(colors)
    }

    private fun secondaryPaint(colors: PixroostColors, desktop: Boolean): ButtonPaint = if (desktop) {
        ButtonPaint(colors.text, colors.surface, BorderStroke(ButtonConstants.BorderWidth, colors.line))
    } else {
        ButtonPaint(colors.primary, border = BorderStroke(ButtonConstants.BorderWidth, colors.outline))
    }

    private fun disabledPaint(colors: PixroostColors): ButtonPaint {
        val content = colors.text.copy(alpha = ButtonConstants.DISABLED_CONTENT_ALPHA)
        val muted = colors.text.copy(alpha = ButtonConstants.DISABLED_CONTAINER_ALPHA)
        return when (this) {
            Secondary -> ButtonPaint(content, border = BorderStroke(ButtonConstants.BorderWidth, muted))
            Link -> ButtonPaint(content, Color.Transparent)
            Primary, Tonal, Danger, Lamp -> ButtonPaint(content, muted)
        }
    }
}
