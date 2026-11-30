package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens

/** A controlled on/off setting with a visible, accessible [label]. */
@Composable
fun SettingSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    val interactions = remember { MutableInteractionSource() }
    val textColor = PixroostTokens.colors.text
    val body = PixroostTokens.typography.body
    val target = if (desktop) SwitchConstants.DesktopTarget else SwitchConstants.MobileTarget

    Row(
        modifier = modifier
            .defaultMinSize(minWidth = target, minHeight = target)
            .toggleable(
                value = checked,
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { if (enabled) onCheckedChange(it) },
            )
            .padding(vertical = if (desktop) SwitchConstants.DesktopVerticalPadding else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(
            if (desktop) SwitchConstants.DesktopLabelGap else SwitchConstants.MobileLabelGap,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (desktop) {
            DesktopSwitchTrack(checked = checked, enabled = enabled, interactions = interactions)
        } else {
            MobileSwitchTrack(checked = checked, enabled = enabled, interactions = interactions)
        }
        Text(
            text = label,
            color = if (enabled) textColor else textColor.copy(alpha = SwitchConstants.DISABLED_CONTENT_ALPHA),
            style = if (desktop) body.copy(lineHeight = SwitchConstants.DesktopLabelLineHeight) else body,
        )
    }
}
