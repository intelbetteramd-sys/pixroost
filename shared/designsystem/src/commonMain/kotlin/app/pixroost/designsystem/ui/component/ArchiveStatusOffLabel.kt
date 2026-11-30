package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.model.ArchiveStatusState

@Composable
internal fun ArchiveStatusOffLabel(state: ArchiveStatusState.Off, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space12)) {
        ArchiveStatusIcon(ArchiveStatusConstants.OFF_PATH, PixroostTokens.colors.textSecondary)
        Column(Modifier.weight(1f)) { ArchiveStatusText(state) }
    }
}
