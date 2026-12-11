package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import app.pixroost.feature.library.ui.model.LibraryFeedState
import kotlinx.datetime.LocalDate

@Composable
internal fun LibraryTimelineOverlay(
    state: LibraryFeedState,
    grid: LazyGridState,
    onJumpMonth: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleMonth by rememberVisibleLibraryMonth(state.groups, grid)
    val headerBottom by remember(grid) {
        derivedStateOf {
            grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == LibraryGridConstants.HEADER_KEY }
                ?.let { (it.offset.y + it.size.height).coerceAtLeast(0) } ?: 0
        }
    }
    val inset = with(LocalDensity.current) { headerBottom.toDp() }
    LibraryFastScroller(
        timeline = state.timeline,
        visibleMonth = visibleMonth,
        onJumpMonth = onJumpMonth,
        modifier = modifier.padding(top = inset),
        isScrolling = grid.isScrollInProgress,
    )
}
