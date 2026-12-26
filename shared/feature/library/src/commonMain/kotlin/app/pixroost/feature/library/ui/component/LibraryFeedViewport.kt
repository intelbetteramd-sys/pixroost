package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import app.pixroost.feature.library.ui.model.LibraryFeedState
import kotlinx.datetime.LocalDate

/** Keep the month scroller inside the grid bounds and away from the persistent retry action. */
@Composable
internal fun LibraryFeedViewport(
    state: LibraryFeedState,
    grid: LazyGridState,
    onRetry: () -> Unit,
    onJumpMonth: (LocalDate?) -> Unit,
    viewportHeight: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxSize()) {
        if (state.groups.isNotEmpty() && state.error != null) {
            LibraryFeedStatus(state, onRetry, Modifier.heightIn(max = viewportHeight / 2))
        }
        Box(Modifier.fillMaxSize()) {
            content()
            if (state.timeline.size > 1 && state.groups.isNotEmpty()) {
                LibraryTimelineOverlay(state, grid, onJumpMonth, Modifier.align(Alignment.CenterEnd))
            }
        }
    }
}
