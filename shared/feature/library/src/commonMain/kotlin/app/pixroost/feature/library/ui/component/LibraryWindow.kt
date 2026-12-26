package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens

internal object LibraryWindow {
    @Composable
    fun background(desktop: Boolean) = if (desktop) PixroostTokens.colors.surface else PixroostTokens.colors.background

    @Composable
    fun isPhone(widthOverride: Dp? = null): Boolean {
        val width = widthOverride ?: with(LocalDensity.current) {
            LocalWindowInfo.current.containerSize.width.toDp()
        }
        return PixroostTokens.formFactor == PixroostFormFactor.Mobile && width < LibraryGridConstants.ADAPTIVE_WIDTH
    }
}
