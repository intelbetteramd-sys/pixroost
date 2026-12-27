package app.pixroost.feature.library.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import app.pixroost.core.result.AppError
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.library.domain.model.LibraryItem

/** Binds the caller-owned controller and platform actions to the common screen. */
@Composable
fun LibraryFeedRoute(
    controller: LibraryFeedController,
    thumbnail: @Composable (LibraryItem, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    isSynchronizing: Boolean = false,
    isLimitedAccess: Boolean = false,
    connectionError: AppError? = null,
    connectAction: LibraryConnectAction? = null,
    onConnect: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    onOpen: ((LibraryItem) -> Unit)? = null,
    windowWidthDp: Dp? = null,
    selectedAssetId: Long? = null,
    photoOpen: Boolean = false,
    sourceWarning: String? = null,
) {
    val state by controller.state.collectAsState()
    LibraryScreen(
        state = state,
        onFilter = controller::selectFilter,
        onLoadMore = { controller.loadMore() },
        onAutoLoadMore = { controller.loadMore(automatic = true) },
        onLoadNewer = { controller.loadMore(newer = true) },
        onJumpMonth = controller::jumpToMonth,
        onRetry = controller::retry,
        thumbnail = thumbnail,
        modifier = modifier,
        isSynchronizing = isSynchronizing,
        isLimitedAccess = isLimitedAccess,
        sourceWarning = sourceWarning,
        connectionError = connectionError,
        connectAction = connectAction,
        onConnect = onConnect,
        onRefresh = onRefresh,
        onOpen = onOpen,
        onViewport = controller::updateViewport,
        onSelectDensity = controller::selectDensity,
        windowWidthDp = windowWidthDp,
        selectedAssetId = selectedAssetId,
        photoOpen = photoOpen,
    )
}
