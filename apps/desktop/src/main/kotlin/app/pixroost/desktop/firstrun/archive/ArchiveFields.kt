package app.pixroost.desktop.firstrun.archive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import app.pixroost.designsystem.theme.PixroostSpacing.space16
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.desktop.archive.ArchiveCheck
import app.pixroost.desktop.archive.ArchiveSettings.Answer
import java.util.ResourceBundle

@Composable
internal fun ArchiveFields(
    draft: ArchiveDraft,
    enabled: Boolean,
    choose: () -> Unit,
    change: (ArchiveDraft) -> Unit,
    pickerFocus: FocusRequester,
) {
    val strings = ResourceBundle.getBundle("setup_archive")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(space16)) {
        Text(
            strings.getString("intro"),
            color = PixroostTokens.colors.textSecondary,
            style = PixroostTokens.typography.body,
        )
        ArchiveFolder(draft, enabled, choose, pickerFocus, strings)
        val ready = draft.check as? ArchiveCheck.Ready
        if (ready != null) {
            if (ready.detectedCloud == null) {
                SyncQuestion(draft.answer, enabled, strings) { change(draft.copy(answer = it)) }
            }
            val cloud = ready.detectedCloud ?: (draft.answer as? Answer.Synced)?.cloud
            ArchiveWarnings(ready, cloud, enabled, choose, strings)
        }
        ArchiveLayouts(draft, enabled, change, strings)
    }
}
