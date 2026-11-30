package app.pixroost.designsystem.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The cleanup action for copies whose originals are verified on the computer. */
@Composable
fun LampButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
) {
    TextActionButton(
        text = text,
        onClick = onClick,
        variant = ButtonVariant.Lamp,
        modifier = modifier,
        enabled = enabled,
        icon = icon,
    )
}
