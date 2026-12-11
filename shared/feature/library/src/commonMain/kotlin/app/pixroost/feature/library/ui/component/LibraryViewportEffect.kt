package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.feature.library.ui.model.LibraryFeedState
import kotlinx.coroutines.flow.distinctUntilChanged

/** Reconciles a retained asset identity with grid indices after refresh and section restoration. */
@Composable
internal fun LibraryViewportEffect(
    state: LibraryFeedState,
    grid: LazyGridState,
    onViewport: (LibraryFeedAnchor?) -> Unit,
) {
    val index = remember(state.groups) { LibraryViewportIndex(state.groups) }
    val report by rememberUpdatedState(onViewport)
    var displayedPosition by rememberSaveable { mutableLongStateOf(state.positionVersion) }
    LaunchedEffect(grid, state.groups, state.positionVersion) {
        val anchor = state.anchor
        val target = anchor?.let { index.indexOf(it.cursor.assetId) }
        if (anchor != null && target != null) {
            grid.scrollToItem(target, anchor.scrollOffset)
        } else if (displayedPosition != state.positionVersion) {
            grid.scrollToItem(if (state.startAtMonth) LibraryGridConstants.HEADER_ITEMS else 0)
        }
        displayedPosition = state.positionVersion
        snapshotFlow { index.anchorAt(grid) }
            .distinctUntilChanged()
            .collect { report(it) }
    }
}
