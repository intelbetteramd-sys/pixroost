package app.pixroost.desktop.firstrun.ui.component

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import app.pixroost.designsystem.theme.PixroostSpacing.space16
import app.pixroost.designsystem.theme.PixroostSpacing.space8
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.SecondaryButton
import app.pixroost.desktop.firstrun.ui.model.SetupState
import java.util.ResourceBundle

@Composable
internal fun SetupSources(
    state: SetupState,
    strings: ResourceBundle,
    toggle: (Int) -> Unit,
    choose: () -> Unit,
    pickerFocus: FocusRequester,
) {
    val colors = PixroostTokens.colors
    val type = PixroostTokens.typography
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(space16)) {
        Text(strings.getString("foldersIntro"), color = colors.textSecondary, style = type.body)
        Text(strings.getString("sources"), color = colors.text, style = type.bodyStrong)
        if (state.folders.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().border(SetupUiConstants.Border, colors.line, PixroostTokens.shapes.card)
                    .padding(space16),
                verticalArrangement = Arrangement.spacedBy(space8),
            ) {
                state.folders.forEachIndexed { index, item ->
                    val suffix = when {
                        item.connected -> strings.getString("registered")
                        item.synced -> strings.getString("synced")
                        else -> null
                    }
                    SetupCheck(
                        item.path.fileName?.toString() ?: item.path.toString(),
                        item.checked,
                        { toggle(index) },
                        Modifier.testTag("setup-folder-$index"),
                        !item.connected && state.editable,
                        listOfNotNull(item.path.toString(), suffix).joinToString(" · "),
                    )
                }
            }
        }
        SecondaryButton(
            strings.getString("add"),
            choose,
            Modifier.testTag("setup-source-pick").focusRequester(pickerFocus),
            state.editable,
        )
        Text(strings.getString("later"), color = colors.textSecondary, style = type.caption)
    }
}
