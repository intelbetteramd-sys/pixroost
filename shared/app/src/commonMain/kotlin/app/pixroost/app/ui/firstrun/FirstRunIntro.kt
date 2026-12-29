package app.pixroost.app.ui.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.pixroost.app.resources.Res
import app.pixroost.app.resources.first_run_access
import app.pixroost.app.resources.first_run_denied
import app.pixroost.app.resources.first_run_limited
import app.pixroost.app.resources.first_run_phone
import app.pixroost.app.resources.first_run_settings
import app.pixroost.app.resources.first_run_welcome
import app.pixroost.designsystem.LampMark
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FirstRunIntro(
    step: FirstRunStep,
    canSelect: Boolean,
    permissionGroup: GalleryPermissionGroup,
    partial: PartialGalleryAccess,
) {
    val colors = PixroostTokens.colors
    val typography = PixroostTokens.typography
    val title = when (step) {
        FirstRunStep.Welcome -> Res.string.first_run_welcome
        FirstRunStep.Access -> Res.string.first_run_access
        FirstRunStep.Limited -> Res.string.first_run_limited
        FirstRunStep.Denied -> Res.string.first_run_denied
        FirstRunStep.Settings -> Res.string.first_run_settings
    }
    Column {
        if (step == FirstRunStep.Welcome) {
            LampMark(
                outline = colors.onLamp,
                modifier = Modifier.padding(top = PixroostSpacing.space16)
                    .size(FirstRunConstants.MARK_SIZE)
                    .background(colors.primary, PixroostTokens.shapes.plate)
                    .padding(PixroostSpacing.space12),
            )
        } else {
            Text(stringResource(Res.string.first_run_phone), style = typography.caption, color = colors.textSecondary)
        }
        Text(
            text = stringResource(title),
            modifier = Modifier.padding(top = PixroostSpacing.space24, bottom = PixroostSpacing.space8)
                .testTag("first-run-title")
                .semantics { heading() },
            style = typography.title,
            color = colors.text,
        )
        Text(
            text = firstRunDescription(step, partial),
            style = typography.body,
            color = colors.textSecondary,
        )
        FirstRunPoints(step, canSelect, permissionGroup)
    }
}
