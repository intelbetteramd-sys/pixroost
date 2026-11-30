package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.model.ArchiveStatusState

@Composable
internal fun ArchiveStatusText(state: ArchiveStatusState) {
    Column {
        Text(
            state.title,
            modifier = Modifier.fillMaxWidth(),
            style = PixroostTokens.typography.bodyStrong,
            color = PixroostTokens.colors.text,
        )
        if (state.description.isNotEmpty()) {
            Text(
                state.description,
                modifier = Modifier.fillMaxWidth(),
                style = PixroostTokens.typography.caption,
                color = PixroostTokens.colors.textSecondary,
            )
        }
    }
}
