package app.pixroost.designsystem.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A text action with Fluent underlining on desktop. */
@Composable
fun LinkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
) {
    TextActionButton(
        text = text,
        onClick = onClick,
        variant = ButtonVariant.Link,
        modifier = modifier,
        enabled = enabled,
        icon = icon,
    )
}
