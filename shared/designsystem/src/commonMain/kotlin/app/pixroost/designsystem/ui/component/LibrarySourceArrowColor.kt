package app.pixroost.designsystem.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
@ReadOnlyComposable
internal fun librarySourceArrowColor(selected: Boolean): Color = when {
    !selected -> PixroostTokens.colors.textSecondary
    PixroostTokens.formFactor == PixroostFormFactor.Desktop -> PixroostTokens.colors.onPrimary
    else -> PixroostTokens.colors.onTonal
}
