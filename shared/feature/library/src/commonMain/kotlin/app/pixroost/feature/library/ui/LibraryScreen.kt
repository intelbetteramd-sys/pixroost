package app.pixroost.feature.library.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pixroost.core.result.AppError
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.ui.component.LibraryEmptyState
import app.pixroost.feature.library.ui.component.LibraryFeedFocus
import app.pixroost.feature.library.ui.component.LibraryFeedGrid
import app.pixroost.feature.library.ui.component.LibraryFeedHeader
import app.pixroost.feature.library.ui.component.LibraryGridPresentation
import app.pixroost.feature.library.ui.component.LibraryTimelineOverlay
import app.pixroost.feature.library.ui.component.LibraryViewportEffect
import app.pixroost.feature.library.ui.component.LibraryViewportIndex
import app.pixroost.feature.library.ui.component.LibraryWindow
import app.pixroost.feature.library.ui.component.libraryDensityGesture
import app.pixroost.feature.library.ui.component.libraryDensitySemantics
import app.pixroost.feature.library.ui.component.libraryGridPadding
import app.pixroost.feature.library.ui.component.rememberLibraryGridPresentation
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
    isLimitedAccess: Boolean = false,
    connectionError: AppError? = null,
    connectAction: LibraryConnectAction? = null,
    onConnect: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    onOpen: ((LibraryItem) -> Unit)? = null,
    onViewport: (LibraryFeedAnchor?) -> Unit = {},
    onSelectDensity: (Int) -> Unit = {},
    windowWidthDp: Dp? = null,
    selectedAssetId: Long? = null,
    photoOpen: Boolean = false,
) {
    val grid = rememberLazyGridState()
    val focus = LibraryFeedFocus.rememberFocus(selectedAssetId, grid, state, photoOpen)

    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    val background = if (desktop) PixroostTokens.colors.surface else PixroostTokens.colors.background
    val phone = LibraryWindow.isPhone(windowWidthDp)
    BoxWithConstraints(modifier.fillMaxSize().background(background)) {
        val presentation = rememberLibraryGridPresentation(
            state,
            grid,
            phone,
            desktop,
            maxWidth,
            onViewport,
            onSelectDensity,
        )
        LibraryFeedGrid(
            state = state,
            columns = presentation.columns,
            grid = grid,
            onLoadMore = onLoadMore,
            onRetry = onRetry,
            onOpen = onOpen,
            selectedAssetId = selectedAssetId,
            focus = focus,
            modifier = Modifier.fillMaxSize().libraryDensityGesture(phone, presentation::zoom)
                .libraryDensitySemantics(presentation),
            thumbnail = thumbnail,
            contentPadding = libraryGridPadding(phone, desktop),
            viewportHeight = maxHeight,
            emptyContent = { emptyModifier ->
                LibraryEmptyState(
                    state, { onFilter(LibraryFilter.All) }, onRetry, connectAction, onConnect, emptyModifier,
                    connectionError = connectionError, onRefresh = onRefresh,
                    isSynchronizing = isSynchronizing,
                )
            },
        ) {
            LibraryFeedHeader(
                state = state,
                onFilter = onFilter,
                isSynchronizing = isSynchronizing,
                isLimitedAccess = isLimitedAccess,
                connectionError = connectionError,
                connectAction = connectAction,
                onConnect = onConnect,
                onRefresh = onRefresh,
                horizontalInset = if (phone) PixroostSpacing.space16 else 0.dp,
            )
        }
        if (state.timeline.size > 1 && state.groups.isNotEmpty()) {
            LibraryTimelineOverlay(
                state = state,
                grid = grid,
                onJumpMonth = onJumpMonth,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}
