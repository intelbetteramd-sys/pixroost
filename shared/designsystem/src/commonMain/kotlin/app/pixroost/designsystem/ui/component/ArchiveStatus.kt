package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.model.ArchiveStatusState

/** The off state requires an explicit action; opening the status never enables auto-archive. */
@Composable
fun ArchiveStatus(
    state: ArchiveStatusState,
    onOpenDevices: () -> Unit,
    onEnableArchive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PixroostTokens.colors
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val background = when (state) {
        is ArchiveStatusState.Verified -> colors.lampTint
        is ArchiveStatusState.Waiting -> colors.tonal
        is ArchiveStatusState.Paused, is ArchiveStatusState.Off -> colors.surface
    }
    val border = if (state is ArchiveStatusState.Paused || state is ArchiveStatusState.Off) {
        BorderStroke(ArchiveStatusConstants.BORDER, colors.line)
    } else {
        null
    }
    if (state is ArchiveStatusState.Off) {
        Surface(modifier, shape = PixroostTokens.shapes.plate, color = background, border = border) {
            ArchiveStatusOff(state, onEnableArchive)
        }
    } else {
        Surface(
            onClick = onOpenDevices,
            modifier = modifier.controlFocusRing(PixroostTokens.shapes.plate, focused),
            interactionSource = interactions,
            shape = PixroostTokens.shapes.plate,
            color = background,
            border = border,
        ) {
            ArchiveStatusContent(state)
        }
    }
}
