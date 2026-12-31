package app.pixroost.desktop.firstrun.archive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostSpacing.space4
import app.pixroost.designsystem.theme.PixroostSpacing.space8
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.SecondaryButton
import app.pixroost.desktop.archive.ArchiveCheck
import java.util.ResourceBundle

@Composable
internal fun ArchiveFolder(
    draft: ArchiveDraft,
    enabled: Boolean,
    choose: () -> Unit,
    pickerFocus: FocusRequester,
    strings: ResourceBundle,
) {
    val colors = PixroostTokens.colors
    val type = PixroostTokens.typography
    val label = strings.getString("folder")
    val check = draft.check
    val path = draft.path ?: (check as? ArchiveCheck.Ready)?.path
    val problem = (check as? ArchiveCheck.Blocked)?.let { strings.getString("blocked.$it") }
    Column(verticalArrangement = Arrangement.spacedBy(space4)) {
        Text(label, color = colors.text, style = type.bodyStrong)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < ArchiveConstants.INLINE_WIDTH * LocalDensity.current.fontScale
            val pick: @Composable () -> Unit = {
                SecondaryButton(
                    strings.getString("pick"),
                    choose,
                    Modifier.testTag("setup-archive-pick").focusRequester(pickerFocus),
                    enabled,
                )
            }
            val value = path?.toString().orEmpty()
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(space8)) {
                    ArchiveInput(value, label, enabled, Modifier.fillMaxWidth(), problem)
                    pick()
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ArchiveInput(value, label, enabled, Modifier.weight(1f), problem)
                    pick()
                }
            }
        }
        val hint = when (check) {
            is ArchiveCheck.Ready -> freeSpace(check.usableBytes, strings)
            is ArchiveCheck.Blocked -> problem
            ArchiveCheck.Cancelled, null -> if (path == null) strings.getString("empty") else null
        }
        if (hint != null) {
            Text(
                hint,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = if (problem == null) colors.textSecondary else colors.danger,
                style = type.caption,
            )
        }
    }
}
