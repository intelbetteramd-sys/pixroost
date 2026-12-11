package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_jump_month
import app.pixroost.library.domain.model.LibraryTimelineEntry
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryFastScroller(
    timeline: List<LibraryTimelineEntry>,
    visibleMonth: LocalDate?,
    onJumpMonth: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
    isScrolling: Boolean = false,
) {
    val interaction = remember(timeline) { LibraryFastScrollInteraction() }
    val index = interaction.draggedIndex ?: timeline.indexOfFirst { it.monthStart == visibleMonth }.coerceAtLeast(0)
    val monthLabel = LibraryDateText.month(timeline[index].monthStart)
    val description = stringResource(Res.string.feed_jump_month)
    val colors = PixroostTokens.colors
    val round = PixroostTokens.shapes.round
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    val painted = rememberFastScrollVisibility(desktop, isScrolling, interaction)
    val handleHeight = if (desktop) LibraryGridConstants.DESKTOP_SCROLLER_HEIGHT else LibraryGridConstants.SCROLLER_HIT
    val handleWidth = if (desktop) LibraryGridConstants.DESKTOP_SCROLLER_THUMB else LibraryGridConstants.SCROLLER_THUMB

    Row(modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
        if (interaction.draggedIndex != null) {
            Text(
                monthLabel,
                Modifier.widthIn(max = LibraryGridConstants.SCROLLER_BUBBLE_MAX_WIDTH)
                    .background(colors.inverse, PixroostTokens.shapes.plate).padding(PixroostSpacing.space8),
                style = PixroostTokens.typography.bodyStrong,
                color = colors.onInverse,
            )
        }
        BoxWithConstraints(Modifier.fillMaxHeight().width(LibraryGridConstants.SCROLLER_HIT)) {
            val height = handleHeight.coerceAtMost(maxHeight)
            val fraction = index.toFloat() / timeline.lastIndex.coerceAtLeast(1)
            val offset = (maxHeight - height).coerceAtLeast(0.dp) * fraction
            val density = LocalDensity.current
            if (painted) {
                Box(
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = PixroostSpacing.space4)
                        .width(LibraryGridConstants.SCROLLER_TRACK).background(colors.line, round),
                )
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = -PixroostSpacing.space4, y = offset).height(height)
                        .width(handleWidth).background(colors.primary, round),
                )
            }
            val targetOffset = interaction.origin?.let { with(density) { it.toDp() } } ?: offset
            LibraryFastScrollHandle(
                interaction, description, monthLabel, painted,
                offset = with(density) { offset.toPx() },
                trackHeight = with(density) { maxHeight.toPx() },
                lastIndex = timeline.lastIndex,
                onSelect = { onJumpMonth(timeline[it].monthStart) },
                modifier = Modifier.offset(y = targetOffset).height(height).width(LibraryGridConstants.SCROLLER_HIT),
            ) {
                LibraryMonthMenu(timeline, interaction.expanded, { interaction.expanded = false }, onJumpMonth)
            }
        }
    }
}
