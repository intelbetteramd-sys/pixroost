package app.pixroost.desktop.firstrun.archive

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.theme.PixroostSpacing.space12
import app.pixroost.designsystem.theme.PixroostSpacing.space16
import app.pixroost.designsystem.theme.PixroostSpacing.space4
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.desktop.archive.ArchiveCloud
import app.pixroost.desktop.archive.ArchiveSettings.Answer
import java.util.ResourceBundle

@Composable
internal fun SyncQuestion(answer: Answer?, enabled: Boolean, strings: ResourceBundle, onAnswer: (Answer) -> Unit) {
    val colors = PixroostTokens.colors
    val type = PixroostTokens.typography
    val shape = PixroostTokens.shapes.plate
    val synced = answer as? Answer.Synced
    val provider = synced?.cloud ?: ArchiveCloud.YANDEX
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.background, shape)
            .border(ArchiveConstants.BORDER, colors.line, shape)
            .padding(horizontal = space16, vertical = space12)
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(space4),
    ) {
        Text(strings.getString("question"), color = colors.text, style = type.bodyStrong)
        Text(strings.getString("why"), color = colors.textSecondary, style = type.caption)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(space12),
            verticalArrangement = Arrangement.spacedBy(space4),
        ) {
            ArchiveOption(
                strings.getString("yes"),
                synced != null,
                enabled,
                onSelect = { onAnswer(Answer.Synced(provider)) },
            )
            CloudMenu(provider, enabled && synced != null, strings) { onAnswer(Answer.Synced(it)) }
        }
        ArchiveOption(
            strings.getString("local"),
            answer == Answer.Local,
            enabled,
            onSelect = { onAnswer(Answer.Local) },
        )
        ArchiveOption(
            strings.getString("unknown"),
            answer == Answer.Unknown,
            enabled,
            onSelect = { onAnswer(Answer.Unknown) },
        )
        if (answer == null || answer == Answer.Unknown) {
            Text(strings.getString("optional"), color = colors.textSecondary, style = type.caption)
        }
    }
}
