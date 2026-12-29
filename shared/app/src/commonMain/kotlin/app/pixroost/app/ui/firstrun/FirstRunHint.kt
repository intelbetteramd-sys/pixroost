package app.pixroost.app.ui.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun FirstRunHint(text: String, modifier: Modifier = Modifier) {
    val colors = PixroostTokens.colors
    val shape = PixroostTokens.shapes.plate
    Box(
        modifier.fillMaxWidth().background(colors.surface, shape)
            .border(1.dp, colors.line, shape)
            .padding(horizontal = PixroostSpacing.space16, vertical = PixroostSpacing.space12),
    ) {
        FirstRunPoint(text, icon = FirstRunConstants.INFO)
    }
}
