package app.pixroost.designsystem.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The main action on a screen. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
) {
    TextActionButton(
        text = text,
        onClick = onClick,
        variant = ButtonVariant.Primary,
        modifier = modifier,
        enabled = enabled,
        icon = icon,
    )
}
