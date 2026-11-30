package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens

/** An icon-only action named by [contentDescription] for accessibility. */
@Composable
fun LabeledIconButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: @Composable () -> Unit,
) {
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    val target = if (desktop) ButtonConstants.DesktopTarget else ButtonConstants.MobileTarget
    val iconSize = if (desktop) ButtonConstants.DesktopIconSize else ButtonConstants.MobileIconSize
    val textColor = PixroostTokens.colors.text
    ButtonSurface(
        onClick = onClick,
        modifier = modifier
            .semantics { this.contentDescription = contentDescription }
            .size(target),
        enabled = enabled,
        paint = ButtonPaint(
            content = if (enabled) textColor else textColor.copy(alpha = ButtonConstants.DISABLED_CONTENT_ALPHA),
        ),
    ) {
        Box(contentAlignment = Alignment.Center, propagateMinConstraints = false) {
            Box(
                modifier = Modifier.size(iconSize).clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
                propagateMinConstraints = true,
            ) { icon() }
        }
    }
}
