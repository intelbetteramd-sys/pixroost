package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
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
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    val gap = LibraryGridConstants.TILE_GAP
    val badgePadding = PixroostSpacing.space4

    BoxWithConstraints(modifier) {
        val visible = with(density) {
            LibraryPlaceLayout.icons(
                locations.size,
                maxWidth.toPx(),
                LibraryGridConstants.SOURCE_MARK_SIZE.toPx(),
                gap.toPx(),
            ) { hidden ->
                measure.measure("+$hidden", style = style, maxLines = 1).size.width + badgePadding.toPx() * 2
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
            locations.take(visible).forEach { SourceMark(kind = it.kind.feedSourceMark(), thumbnail = true) }
            val hidden = locations.size - visible
            if (hidden > 0) {
                Text(
                    "+$hidden",
                    modifier = Modifier.clearAndSetSemantics { hideFromAccessibility() }
                        .heightIn(min = LibraryGridConstants.SOURCE_MARK_SIZE)
                        .background(LibraryThumbnailColors.background, PixroostTokens.shapes.round)
                        .border(1.dp, LibraryThumbnailColors.outline, PixroostTokens.shapes.round)
                        .padding(horizontal = badgePadding),
                    color = LibraryThumbnailColors.ink,
                    style = style,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
