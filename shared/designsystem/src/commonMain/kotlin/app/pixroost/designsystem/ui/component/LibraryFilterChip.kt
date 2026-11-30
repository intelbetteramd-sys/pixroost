package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun LibraryFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = PixroostTokens.colors
    val mobile = PixroostTokens.formFactor == PixroostFormFactor.Mobile
    val height = if (mobile) LibraryFilterConstants.MOBILE_HEIGHT else LibraryFilterConstants.DESKTOP_HEIGHT
    val target = if (mobile) LibraryFilterConstants.MOBILE_TARGET else height
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides target) {
        FilterChip(
            selected = selected,
            onClick = { if (enabled) onClick() },
            label = {
                Text(
                    text,
                    style = if (mobile && selected) PixroostTokens.typography.label else PixroostTokens.typography.body,
                )
            },
            modifier = modifier
                .heightIn(min = height)
                .controlFocusRing(PixroostTokens.shapes.small, enabled && focused),
            interactionSource = interactions,
            trailingIcon = trailingIcon,
            enabled = enabled,
            shape = PixroostTokens.shapes.small,
            border = if (selected) null else BorderStroke(1.dp, colors.outline),
            colors = FilterChipDefaults.filterChipColors(
                containerColor = if (mobile) Color.Transparent else colors.surface,
                labelColor = colors.text,
                selectedContainerColor = if (mobile) colors.tonal else colors.primary,
                selectedLabelColor = if (mobile) colors.onTonal else colors.onPrimary,
            ),
        )
    }
}
