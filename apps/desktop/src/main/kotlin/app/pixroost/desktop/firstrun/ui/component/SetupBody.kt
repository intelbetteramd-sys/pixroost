package app.pixroost.desktop.firstrun.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostSpacing.space16
import app.pixroost.designsystem.theme.PixroostSpacing.space24
import app.pixroost.designsystem.theme.PixroostSpacing.space32
import app.pixroost.designsystem.theme.PixroostSpacing.space8
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.desktop.firstrun.SetupActions
import app.pixroost.desktop.firstrun.SetupStep
import app.pixroost.desktop.firstrun.archive.ArchiveFields
import app.pixroost.desktop.firstrun.ui.model.SetupState
import java.util.ResourceBundle

@Composable
internal fun SetupBody(
    state: SetupState,
    actions: SetupActions,
    strings: ResourceBundle,
    tray: Boolean,
    choose: () -> Unit,
    pickerFocus: FocusRequester,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = space32, vertical = space24),
        verticalArrangement = Arrangement.spacedBy(space16),
    ) {
        if (state.step == SetupStep.Welcome) {
            SetupWelcome(strings)
        } else {
            SetupSteps(state.step, strings)
            Text(
                strings.getString(state.step.name),
                Modifier.semantics { heading() },
                color = PixroostTokens.colors.text,
                style = PixroostTokens.typography.heading,
            )
            when (state.step) {
                SetupStep.Archive -> ArchiveFields(state.archive, state.editable, choose, actions::change, pickerFocus)
                SetupStep.Folders -> SetupSources(state, strings, actions::toggleFolder, choose, pickerFocus)
                SetupStep.Done -> SetupSummary(state, strings, tray, actions::toggleStartup)
                else -> Unit
            }
        }
    }
}
