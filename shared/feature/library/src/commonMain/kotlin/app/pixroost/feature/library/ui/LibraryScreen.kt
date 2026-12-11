package app.pixroost.feature.library.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.pixroost.core.result.AppError
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.ui.component.LibraryFastScroller
import app.pixroost.feature.library.ui.component.LibraryFeedGrid
import app.pixroost.feature.library.ui.component.LibraryFeedHeader
import app.pixroost.feature.library.ui.component.LibraryGridConstants
import app.pixroost.feature.library.ui.component.LibraryViewportEffect
import app.pixroost.feature.library.ui.component.rememberVisibleLibraryMonth
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryItem
import kotlinx.datetime.LocalDate

@Composable
fun LibraryScreen(
    state: LibraryFeedState,
    onFilter: (LibraryFilter) -> Unit,
    onLoadMore: () -> Unit,
    onJumpMonth: (LocalDate?) -> Unit,
    onRetry: () -> Unit,
    thumbnail: @Composable (LibraryItem, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    isSynchronizing: Boolean = false,
    connectionError: AppError? = null,
    connectAction: LibraryConnectAction? = null,
    onConnect: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    onOpen: ((LibraryItem) -> Unit)? = null,
    onViewport: (LibraryFeedAnchor?) -> Unit = {},
) {
    val grid = rememberLazyGridState()
    LibraryViewportEffect(state, grid, onViewport)

    BoxWithConstraints(modifier.fillMaxSize().background(PixroostTokens.colors.background)) {
        val adaptive = maxWidth >= LibraryGridConstants.ADAPTIVE_WIDTH ||
            PixroostTokens.formFactor == PixroostFormFactor.Desktop
        val columns = if (adaptive) {
            GridCells.Adaptive(LibraryGridConstants.MIN_ADAPTIVE_TILE)
        } else {
            GridCells.Fixed(LibraryGridConstants.PHONE_COLUMNS)
        }
        val showTimeline = state.timeline.size > 1 && state.groups.isNotEmpty()
        LibraryFeedGrid(
            state = state,
            columns = columns,
            grid = grid,
            onLoadMore = onLoadMore,
            onRetry = onRetry,
            onOpen = onOpen,
            modifier = Modifier.fillMaxSize()
                .padding(end = if (showTimeline) LibraryGridConstants.SCROLLER_HIT else 0.dp),
            thumbnail = thumbnail,
        ) {
            LibraryFeedHeader(
                state = state,
                onFilter = onFilter,
                isSynchronizing = isSynchronizing,
                connectionError = connectionError,
                connectAction = connectAction,
                onConnect = onConnect,
                onRefresh = onRefresh,
            )
        }
        if (showTimeline) {
            val visibleMonth by rememberVisibleLibraryMonth(state.groups, grid)
            LibraryFastScroller(
                timeline = state.timeline,
                visibleMonth = visibleMonth,
                onJumpMonth = onJumpMonth,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}
