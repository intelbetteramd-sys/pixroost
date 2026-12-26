package app.pixroost.app.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.ui.sectionTitle
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens

/** The approved large-text rail grows with its localized labels instead of clipping them. */
@Composable
internal fun WideRail(sections: AppSections, current: AppDestination, onSelect: (AppDestination) -> Unit) {
    val measurer = rememberTextMeasurer()
    val style = PixroostTokens.typography.caption.copy(fontWeight = FontWeight.SemiBold)
    val widest = sections.all.maxOf { measurer.measure(sectionTitle(it), style = style).size.width }
    val labelWidth = with(LocalDensity.current) { widest.toDp() }
    val width = (labelWidth + NavigationUiConstants.WIDE_RAIL_DECORATION)
        .coerceIn(NavigationUiConstants.WIDE_RAIL_MIN, NavigationUiConstants.WIDE_RAIL_MAX)
    Column(
        Modifier.width(width).fillMaxHeight()
            .verticalScroll(rememberScrollState()).selectableGroup()
            .padding(
                horizontal = PixroostSpacing.space12,
                vertical = PixroostSpacing.space16,
            ),
    ) {
        sections.primary.forEach { PaneItem(it, it == current, onSelect, wideRail = true) }
        Spacer(Modifier.weight(1f))
        sections.secondary.forEach { PaneItem(it, it == current, onSelect, wideRail = true) }
    }
}
