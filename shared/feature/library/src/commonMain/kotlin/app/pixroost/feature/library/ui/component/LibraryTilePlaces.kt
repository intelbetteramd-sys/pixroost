package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.SourceMark
import app.pixroost.library.domain.model.LibraryLocation

@Composable
internal fun LibraryTilePlaces(locations: List<LibraryLocation>, modifier: Modifier = Modifier) {
    val style = PixroostTokens.typography.caption
    val colors = PixroostTokens.colors
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    val gap = LibraryGridConstants.TILE_GAP
    val badgePadding = PixroostSpacing.space4

    BoxWithConstraints(modifier) {
        val visible = (minOf(locations.size, LibraryGridConstants.MAX_SOURCE_MARKS) downTo 0).first { count ->
            val hidden = locations.size - count
            val badgeWidth = if (hidden == 0) {
                0.dp
            } else {
                val measured = measure.measure("+$hidden", style = style, maxLines = 1).size.width
                with(density) { measured.toDp() } + badgePadding * 2
            }
            val gaps = if (hidden == 0) (count - 1).coerceAtLeast(0) else count
            count == 0 || LibraryGridConstants.SOURCE_MARK_SIZE * count + gap * gaps + badgeWidth <= maxWidth
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
            locations.take(visible).forEach { SourceMark(kind = it.kind.feedSourceMark(), thumbnail = true) }
            val hidden = locations.size - visible
            if (hidden > 0) {
                Text(
                    "+$hidden",
                    modifier = Modifier.clearAndSetSemantics { hideFromAccessibility() }
                        .background(colors.inverse, PixroostTokens.shapes.plate)
                        .padding(horizontal = badgePadding),
                    color = colors.onInverse,
                    style = style,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
