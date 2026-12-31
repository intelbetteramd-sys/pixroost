package app.pixroost.desktop.firstrun.archive

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import app.pixroost.designsystem.theme.PixroostSpacing.space16
import app.pixroost.designsystem.theme.PixroostSpacing.space8
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.SourceMark
import app.pixroost.designsystem.ui.component.controlFocusRing
import app.pixroost.designsystem.ui.model.SourceMarkKind

@Composable
internal fun ArchiveInput(
    value: String,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    problem: String? = null,
    edit: ((String) -> Unit)? = null,
) {
    val colors = PixroostTokens.colors
    val shape = PixroostTokens.shapes.field
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = edit ?: {},
        enabled = enabled,
        readOnly = edit == null,
        textStyle = PixroostTokens.typography.body.copy(color = colors.text, fontFamily = FontFamily.Monospace),
        cursorBrush = SolidColor(colors.primary),
        modifier = modifier
            .semantics {
                contentDescription = label
                if (problem != null) error(problem)
            }
            .onFocusChanged { focused = it.isFocused }
            .controlFocusRing(shape, focused)
            .background(colors.surface, shape)
            .border(ArchiveConstants.BORDER, if (problem == null) colors.outline else colors.danger, shape)
            .padding(horizontal = space8, vertical = ArchiveConstants.INSET),
        decorationBox = { input ->
            Row(horizontalArrangement = Arrangement.spacedBy(space8), verticalAlignment = Alignment.CenterVertically) {
                if (edit == null) SourceMark(SourceMarkKind.Folder, Modifier.size(space16))
                Box(Modifier.weight(1f)) { input() }
            }
        },
    )
}
