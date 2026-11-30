package app.pixroost.designsystem.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A lower-emphasis action with a tonal fill. */
@Composable
fun TonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
) {
    TextActionButton(
        text = text,
        onClick = onClick,
        variant = ButtonVariant.Tonal,
        modifier = modifier,
        enabled = enabled,
        icon = icon,
    )
}
