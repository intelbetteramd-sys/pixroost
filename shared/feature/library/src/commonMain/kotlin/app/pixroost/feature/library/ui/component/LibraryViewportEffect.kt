package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.feature.library.ui.model.LibraryFeedState
import kotlinx.coroutines.flow.distinctUntilChanged

/** Reconciles a retained asset identity with grid indices after refresh and section restoration. */
@Composable
internal fun LibraryViewportEffect(
    state: LibraryFeedState,
    grid: LazyGridState,
    onViewport: (LibraryFeedAnchor?, Long) -> Unit,
    layoutKey: Any? = null,
    pendingAnchor: LibraryFeedAnchor? = null,
    layoutAnchor: LibraryFeedAnchor? = null,
    onRestoreComplete: () -> Unit = {},
) {
    val index = remember(state.groups) { LibraryViewportIndex(state.groups) }
    val report by rememberUpdatedState(onViewport)
    val restored by rememberUpdatedState(onRestoreComplete)
    var displayedPosition by rememberSaveable { mutableLongStateOf(state.positionVersion) }
    var displayedLayout by remember { mutableStateOf(layoutKey) }
    // A previous collector can still call the updated callback. Keep its original window identity.
    val windowVersion = state.windowVersion
    LaunchedEffect(grid, state.groups, state.positionVersion, layoutKey, windowVersion) {
        val resizedAnchor = layoutAnchor.takeIf {
            displayedLayout != layoutKey && displayedPosition == state.positionVersion
        }
        val anchor = pendingAnchor ?: resizedAnchor ?: state.anchor
        val target = anchor?.let { index.indexOf(it.cursor.assetId) }
        if ((anchor != null && target != null) || displayedPosition != state.positionVersion) {
            // BoxWithConstraints starts effects during subcomposition. Remeasure only outside that layout pass.
            withFrameNanos { }
        }
        if (anchor != null && target != null) {
            grid.restoreLibraryAnchor(target, anchor)
        } else if (displayedPosition != state.positionVersion) {
            grid.scrollToItem(if (state.startAtMonth) LibraryGridConstants.HEADER_ITEMS else 0)
        }
        displayedPosition = state.positionVersion
        displayedLayout = layoutKey
        restored()
        snapshotFlow { index.anchorAt(grid) }
            .distinctUntilChanged()
            .collect { report(it, windowVersion) }
    }
}
