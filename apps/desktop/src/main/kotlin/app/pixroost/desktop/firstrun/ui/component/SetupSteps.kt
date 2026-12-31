package app.pixroost.desktop.firstrun.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.pixroost.designsystem.theme.PixroostSpacing.space32
import app.pixroost.designsystem.theme.PixroostSpacing.space8
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.desktop.firstrun.SetupStep
import java.util.ResourceBundle

@Composable
internal fun SetupSteps(step: SetupStep, strings: ResourceBundle) {
    val colors = PixroostTokens.colors
    val type = PixroostTokens.typography
    val round = PixroostTokens.shapes.round
    val progress = strings.getString("step").format(step.ordinal)
    BoxWithConstraints(Modifier.semantics { stateDescription = progress }) {
        if (maxWidth < SetupUiConstants.Compact * LocalDensity.current.fontScale) {
            Text(progress + " · " + strings.getString("step.$step"), color = colors.textSecondary, style = type.caption)
        } else {
            Row(
                Modifier.heightIn(min = space32),
                horizontalArrangement = Arrangement.spacedBy(space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (page in listOf(SetupStep.Archive, SetupStep.Folders, SetupStep.Done)) {
                    if (page != SetupStep.Archive) {
                        Spacer(
                            Modifier.width(
                                SetupUiConstants.Check,
                            ).height(SetupUiConstants.Border).background(colors.outline),
                        )
                    }
                    val selected = page == step
                    val done = page < step
                    val mark = when {
                        done -> Modifier.background(colors.primary, round)
                        selected -> Modifier.border(SetupUiConstants.Selected, colors.primary, round)
                        else -> Modifier.border(SetupUiConstants.Border, colors.outline, round)
                    }
                    Box(
                        Modifier.size(SetupUiConstants.Dot * LocalDensity.current.fontScale).then(mark),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (done) {
                            SetupTick()
                        } else {
                            Text(
                                page.ordinal.toString(),
                                style = type.caption,
                                color = colors.primary,
                            )
                        }
                    }
                    Text(
                        strings.getString("step.$page"),
                        style = if (selected) type.bodyStrong else type.body,
                        color = if (selected || done) colors.text else colors.textSecondary,
                    )
                }
            }
        }
    }
}
