package app.pixroost.designsystem.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens

/** Match the text button's unbroken label, padding and desktop minimum before choosing a row. */
@Composable
internal fun archiveActionWidth(label: String): Dp {
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    val style = PixroostTokens.typography.label
    val labelSize = rememberTextMeasurer().measure(
        text = AnnotatedString(label),
        style = if (desktop) style.copy(fontWeight = FontWeight.Normal) else style,
        softWrap = false,
        maxLines = 1,
    ).size
    val padding = if (desktop) ButtonConstants.DesktopHorizontalPadding else ButtonConstants.MobileHorizontalPadding
    val naturalWidth = with(LocalDensity.current) { labelSize.width.toDp() } + padding * 2
    return if (desktop) maxOf(naturalWidth, ButtonConstants.DesktopWidth) else naturalWidth
}
