package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.feature.library.ui.model.LibraryFeedState

/** Capture identity before width/density changes and consume that snapshot only for the new layout. */
@Composable
internal fun rememberLibraryGridPresentation(
    state: LibraryFeedState,
    grid: LazyGridState,
    phone: Boolean,
    desktop: Boolean,
    width: Dp,
    onViewport: (LibraryFeedAnchor?, Long) -> Unit,
    onSelectDensity: (Int) -> Unit,
): LibraryGridPresentation {
    var pendingAnchor by remember(state.positionVersion) { mutableStateOf<LibraryFeedAnchor?>(null) }
    val presentation = LibraryGridPresentation.rememberPresentation(
        phone,
        desktop,
        onBeforeChange = { pendingAnchor = LibraryViewportIndex(state.groups).anchorAt(grid) },
        externalColumns = state.selectedColumns,
        onSelect = onSelectDensity,
    )
    val layoutKey = width to presentation.columns
    val layoutAnchor = remember(layoutKey) { LibraryViewportIndex(state.groups).anchorAt(grid) }
    LibraryViewportEffect(state, grid, onViewport, layoutKey, pendingAnchor, layoutAnchor) { pendingAnchor = null }
    return presentation
}
