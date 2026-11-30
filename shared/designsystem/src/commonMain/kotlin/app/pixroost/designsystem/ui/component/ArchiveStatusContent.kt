package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.pixroost.designsystem.LampMark
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.model.ArchiveStatusState

@Composable
internal fun ArchiveStatusContent(state: ArchiveStatusState) {
    Row(
        Modifier.padding(PixroostSpacing.space16),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space12),
    ) {
        if (state is ArchiveStatusState.Verified) {
            LampMark(
                PixroostTokens.colors.onLamp,
                Modifier.size(ArchiveStatusConstants.ICON_SIZE).clearAndSetSemantics {},
            )
        } else {
            val path = if (state is ArchiveStatusState.Waiting) {
                ArchiveStatusConstants.WAITING_PATH
            } else {
                ArchiveStatusConstants.PAUSED_PATH
            }
            ArchiveStatusIcon(path, PixroostTokens.colors.textSecondary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space4)) {
            ArchiveStatusText(state)
            if (state is ArchiveStatusState.Waiting && state.progress != null) {
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = PixroostTokens.colors.primary,
                    trackColor = PixroostTokens.colors.line,
                )
            }
        }
        ArchiveStatusIcon(ArchiveStatusConstants.CHEVRON_PATH, PixroostTokens.colors.textSecondary)
    }
}
