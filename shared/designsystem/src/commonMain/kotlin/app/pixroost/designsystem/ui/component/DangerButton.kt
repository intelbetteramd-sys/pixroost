package app.pixroost.designsystem.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** An action that deletes items. */
@Composable
fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
) {
    TextActionButton(
        text = text,
        onClick = onClick,
        variant = ButtonVariant.Danger,
        modifier = modifier,
        enabled = enabled,
        icon = icon,
    )
}
