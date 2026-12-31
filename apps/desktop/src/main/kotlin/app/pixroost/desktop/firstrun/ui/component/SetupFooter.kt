package app.pixroost.desktop.firstrun.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostSpacing.space16
import app.pixroost.designsystem.theme.PixroostSpacing.space24
import app.pixroost.designsystem.theme.PixroostSpacing.space8
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.LinkButton
import app.pixroost.designsystem.ui.component.PrimaryButton
import app.pixroost.designsystem.ui.component.SecondaryButton
import app.pixroost.desktop.firstrun.SetupActions
import app.pixroost.desktop.firstrun.SetupStep
import app.pixroost.desktop.firstrun.ui.model.SetupState
import java.util.ResourceBundle

@Composable
internal fun SetupFooter(state: SetupState, actions: SetupActions, strings: ResourceBundle) {
    val colors = PixroostTokens.colors
    val step = state.step
    val next = when {
        state.busy -> "busy"
        state.pendingStep != null -> "retry"
        step == SetupStep.Welcome -> "begin"
        step == SetupStep.Done -> "open"
        else -> "next"
    }
    Column(Modifier.fillMaxWidth().background(colors.background)) {
        HorizontalDivider(color = colors.line)
        if (state.notice != null) {
            Text(
                strings.getString("notice." + state.notice.name),
                Modifier.padding(start = space24, top = space16, end = space24)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                color = colors.text,
                style = PixroostTokens.typography.body,
            )
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = space24, vertical = space16),
            horizontalArrangement = Arrangement.spacedBy(space8, androidx.compose.ui.Alignment.End),
            verticalArrangement = Arrangement.spacedBy(space8),
        ) {
            if (step != SetupStep.Welcome) {
                SecondaryButton(
                    strings.getString("back"),
                    actions::back,
                    Modifier.testTag("setup-back"),
                    state.editable,
                )
            }
            Spacer(Modifier.weight(1f))
            if (step == SetupStep.Folders) {
                LinkButton(strings.getString("skip"), {
                    actions.next(state, true)
                }, Modifier.testTag("setup-skip"), state.editable)
            }
            PrimaryButton(strings.getString(next), {
                actions.next(state)
            }, Modifier.testTag("setup-next"), state.canAdvance)
        }
    }
}
