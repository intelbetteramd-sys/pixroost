package app.pixroost.desktop.firstrun.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostSpacing.space16
import app.pixroost.designsystem.theme.PixroostSpacing.space32
import app.pixroost.designsystem.theme.PixroostSpacing.space8
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.controlFocusRing
import java.util.ResourceBundle

@Composable
internal fun SetupCheck(
    label: String,
    checked: Boolean,
    toggle: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    detail: String? = null,
) {
    val colors = PixroostTokens.colors
    val type = PixroostTokens.typography
    val shape = PixroostTokens.shapes.small
    var focus by remember { mutableStateOf(false) }
    val line = with(LocalDensity.current) { type.body.lineHeight.toDp() }
    val firstLine = maxOf(space32, line)
    Row(
        modifier.fillMaxWidth().heightIn(min = space32).onFocusChanged { focus = it.isFocused }
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = { toggle() }),
        horizontalArrangement = Arrangement.spacedBy(space8),
        verticalAlignment = Alignment.Top,
    ) {
        val box = if (checked) {
            Modifier.background(colors.primary, shape)
        } else {
            Modifier.border(SetupUiConstants.Border, colors.outline, shape)
        }
        Box(
            Modifier.padding(top = (firstLine - SetupUiConstants.Check) / 2)
                .size(SetupUiConstants.Check).controlFocusRing(shape, focus).then(box),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) SetupTick()
        }
        Column(Modifier.padding(top = (firstLine - line) / 2)) {
            Text(label, color = colors.text, style = type.body)
            if (detail != null) Text(detail, color = colors.textSecondary, style = type.caption)
        }
    }
}
