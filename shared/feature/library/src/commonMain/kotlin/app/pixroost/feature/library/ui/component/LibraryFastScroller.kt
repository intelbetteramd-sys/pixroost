package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_jump_month
import app.pixroost.library.domain.model.LibraryTimelineEntry
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
internal fun LibraryFastScroller(
    timeline: List<LibraryTimelineEntry>,
    visibleMonth: LocalDate?,
    onJumpMonth: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draggedIndex by remember(timeline) { mutableStateOf<Int?>(null) }
    var expanded by remember { mutableStateOf(false) }
    val jump by rememberUpdatedState(onJumpMonth)
    val index = draggedIndex ?: timeline.indexOfFirst { it.monthStart == visibleMonth }.coerceAtLeast(0)
    val monthLabel = LibraryDateText.month(timeline[index].monthStart)
    val description = stringResource(Res.string.feed_jump_month)
    val colors = PixroostTokens.colors
    val round = PixroostTokens.shapes.round

    Row(modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
        if (draggedIndex != null) {
            Text(
                monthLabel,
                Modifier.widthIn(max = LibraryGridConstants.SCROLLER_BUBBLE_MAX_WIDTH)
                    .background(colors.inverse, PixroostTokens.shapes.plate)
                    .padding(PixroostSpacing.space8),
                style = PixroostTokens.typography.bodyStrong,
                color = colors.onInverse,
            )
        }
        BoxWithConstraints(
            Modifier.fillMaxHeight().width(LibraryGridConstants.SCROLLER_HIT)
                .semantics {
                    contentDescription = description
                    stateDescription = monthLabel
                }
                .clickable(role = Role.Button) { expanded = true }
                .pointerInput(timeline) {
                    fun indexAt(y: Float): Int =
                        ((y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f) * timeline.lastIndex).roundToInt()
                    detectVerticalDragGestures(
                        onDragStart = { draggedIndex = indexAt(it.y) },
                        onVerticalDrag = { change, _ -> draggedIndex = indexAt(change.position.y) },
                        onDragCancel = { draggedIndex = null },
                        onDragEnd = {
                            val target = draggedIndex
                            draggedIndex = null
                            if (target != null) jump(timeline[target].monthStart)
                        },
                    )
                },
        ) {
            Box(
                Modifier.align(Alignment.Center).fillMaxHeight().width(LibraryGridConstants.SCROLLER_TRACK)
                    .background(colors.line, round),
            )
            val thumbHeight = LibraryGridConstants.SCROLLER_HIT.coerceAtMost(maxHeight)
            val offset = (maxHeight - thumbHeight).coerceAtLeast(0.dp) * (index.toFloat() / timeline.lastIndex)
            Box(
                Modifier.align(Alignment.TopCenter).offset(y = offset).height(thumbHeight)
                    .width(LibraryGridConstants.SCROLLER_THUMB).background(colors.primary, round),
            ) {
                LibraryMonthMenu(timeline, expanded, { expanded = false }, onJumpMonth)
            }
        }
    }
}
