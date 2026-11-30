package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun TextActionButton(
    text: String,
    onClick: () -> Unit,
    variant: ButtonVariant,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
) {
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    val link = variant == ButtonVariant.Link
    val labelStyle = PixroostTokens.typography.label
    ButtonSurface(
        onClick = onClick,
        enabled = enabled,
        paint = variant.paint(PixroostTokens.colors, desktop, enabled),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.textActionButtonSize(desktop, link),
            horizontalArrangement = Arrangement.spacedBy(ButtonConstants.IconGap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier.size(ButtonConstants.InlineIconSize).clearAndSetSemantics {},
                    contentAlignment = Alignment.Center,
                    propagateMinConstraints = true,
                ) { icon() }
            }
            Text(
                text = text,
                style = if (desktop) labelStyle.copy(fontWeight = FontWeight.Normal) else labelStyle,
                textDecoration = if (desktop && link) TextDecoration.Underline else TextDecoration.None,
                textAlign = TextAlign.Center,
            )
        }
    }
}
