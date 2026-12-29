package app.pixroost.app.ui.firstrun

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.pixroost.app.resources.Res
import app.pixroost.app.resources.first_run_all
import app.pixroost.app.resources.first_run_allow
import app.pixroost.app.resources.first_run_free
import app.pixroost.app.resources.first_run_next
import app.pixroost.app.resources.first_run_open_settings
import app.pixroost.app.resources.first_run_request_error
import app.pixroost.app.resources.first_run_retry
import app.pixroost.app.resources.first_run_settings_error
import app.pixroost.app.resources.first_run_skip
import app.pixroost.app.resources.first_run_start
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.PrimaryButton
import app.pixroost.designsystem.ui.component.SecondaryButton
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FirstRunActions(
    step: FirstRunStep,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
    error: Boolean,
    busy: Boolean,
) {
    val primary = when (step) {
        FirstRunStep.Welcome -> Res.string.first_run_start
        FirstRunStep.Access -> Res.string.first_run_allow
        FirstRunStep.Limited -> Res.string.first_run_next
        FirstRunStep.Denied -> Res.string.first_run_retry
        FirstRunStep.Settings -> Res.string.first_run_open_settings
    }
    Column(
        modifier = Modifier.padding(top = PixroostSpacing.space24),
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
    ) {
        if (step == FirstRunStep.Welcome) {
            Text(
                stringResource(Res.string.first_run_free),
                modifier = Modifier.padding(bottom = PixroostSpacing.space8),
                style = PixroostTokens.typography.caption,
                color = PixroostTokens.colors.textSecondary,
            )
        }
        if (error) {
            val message = if (step == FirstRunStep.Settings || step == FirstRunStep.Limited) {
                Res.string.first_run_settings_error
            } else {
                Res.string.first_run_request_error
            }
            Text(
                stringResource(message),
                modifier = Modifier.testTag("first-run-error").semantics { liveRegion = LiveRegionMode.Polite },
                style = PixroostTokens.typography.body,
                color = PixroostTokens.colors.danger,
            )
        }
        PrimaryButton(
            text = stringResource(primary),
            onClick = onPrimary,
            modifier = Modifier.fillMaxWidth().testTag("first-run-primary"),
            enabled = !busy,
        )
        if (step != FirstRunStep.Welcome) {
            val secondary = if (step == FirstRunStep.Limited) Res.string.first_run_all else Res.string.first_run_skip
            SecondaryButton(
                text = stringResource(secondary),
                onClick = onSecondary,
                modifier = Modifier.fillMaxWidth().testTag("first-run-secondary"),
                enabled = !busy,
            )
        }
    }
}
