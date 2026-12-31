package app.pixroost.desktop.firstrun.archive

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostSpacing.space8
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.controlFocusRing

@Composable
internal fun ArchiveOption(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    example: String? = null,
) {
    val colors = PixroostTokens.colors
    val type = PixroostTokens.typography
    val line = with(LocalDensity.current) { type.body.lineHeight.toDp() }
    val inset = ((line - ArchiveConstants.RADIO) / 2).coerceAtLeast(0.dp)
    val round = PixroostTokens.shapes.round
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = ArchiveConstants.INSET),
        horizontalArrangement = Arrangement.spacedBy(space8),
    ) {
        Box(
            Modifier
                .padding(top = inset)
                .size(ArchiveConstants.RADIO)
                .controlFocusRing(round, focused)
                .then(
                    if (selected) {
                        Modifier.background(colors.primary, round)
                    } else {
                        Modifier.border(ArchiveConstants.BORDER, colors.outline, round)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(ArchiveConstants.DOT).background(colors.onPrimary, round))
        }
        Column {
            Text(label, color = if (enabled) colors.text else colors.textSecondary, style = type.body)
            if (example != null) {
                Text(example, color = colors.textSecondary, style = type.caption, fontFamily = FontFamily.Monospace)
            }
        }
    }
}
