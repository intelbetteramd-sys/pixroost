package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun ButtonSurface(
    onClick: () -> Unit,
    enabled: Boolean,
    paint: ButtonPaint,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val hovered by interactions.collectIsHoveredAsState()
    val pressed by interactions.collectIsPressedAsState()
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    val shape = PixroostTokens.shapes.button
    val stateAlpha = when {
        !enabled -> 0f
        pressed -> ButtonConstants.PRESSED_ALPHA
        hovered && desktop -> ButtonConstants.DESKTOP_HOVER_ALPHA
        hovered -> ButtonConstants.MOBILE_HOVER_ALPHA
        else -> 0f
    }
    val target = if (desktop) ButtonConstants.DesktopTarget else ButtonConstants.MobileTarget
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides target) {
        Surface(
            modifier = modifier
                .clickable(
                    interactionSource = interactions,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = { if (enabled) onClick() },
                )
                .minimumInteractiveComponentSize()
                .controlFocusRing(shape, visible = enabled && focused),
            shape = shape,
            color = paint.content.copy(alpha = stateAlpha).compositeOver(paint.container),
            contentColor = paint.content,
            border = paint.border,
            content = content,
        )
    }
}
