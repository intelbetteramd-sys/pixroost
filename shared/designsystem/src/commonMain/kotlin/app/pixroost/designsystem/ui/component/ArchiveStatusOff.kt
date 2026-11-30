package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.ui.model.ArchiveStatusState

@Composable
internal fun ArchiveStatusOff(state: ArchiveStatusState.Off, onEnableArchive: () -> Unit) {
    BoxWithConstraints(Modifier.padding(PixroostSpacing.space16)) {
        val availableWidth = maxWidth
        val scale = LocalDensity.current.fontScale
        val textWidth = ArchiveStatusConstants.MIN_TEXT_WIDTH * scale
        val actionWidth = ArchiveStatusConstants.MIN_ACTION_WIDTH * scale
        val gap = PixroostSpacing.space12
        if (availableWidth >= textWidth + actionWidth + gap) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                ArchiveStatusOffLabel(state, Modifier.weight(1f))
                TonalButton(
                    state.enableLabel,
                    onEnableArchive,
                    Modifier.widthIn(max = availableWidth - textWidth - gap),
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8)) {
                ArchiveStatusOffLabel(state)
                TonalButton(state.enableLabel, onEnableArchive)
            }
        }
    }
}
