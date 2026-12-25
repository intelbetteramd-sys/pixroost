package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import app.pixroost.feature.library.ui.model.LibraryFeedState
import kotlinx.coroutines.flow.first

/** Keeps focus targets only while their tiles are composed. */
internal class LibraryFeedFocus {
    companion object {
        @Composable
        fun rememberFocus(
            selectedAssetId: Long?,
            grid: LazyGridState,
            state: LibraryFeedState,
            photoOpen: Boolean,
        ): LibraryFeedFocus {
            val focus = remember { LibraryFeedFocus() }
            focus.RestoreSelection(selectedAssetId, grid, state, photoOpen)
            return focus
        }
    }

    val gridRequester = FocusRequester()
    private val tiles = mutableMapOf<Long, FocusRequester>()

    @Composable
    fun rememberTileRequester(assetId: Long): FocusRequester {
        val requester = remember(this, assetId) { FocusRequester() }
        DisposableEffect(this, assetId, requester) {
            tiles[assetId] = requester
            onDispose {
                if (tiles[assetId] === requester) tiles.remove(assetId)
            }
        }
        return requester
    }

    @Composable
    private fun RestoreSelection(
        selectedAssetId: Long?,
        grid: LazyGridState,
        state: LibraryFeedState,
        photoOpen: Boolean,
    ) {
        val latest by rememberUpdatedState(state)
        var previousSelection by remember { mutableStateOf(selectedAssetId) }
        var wasPhoto by remember { mutableStateOf(photoOpen) }
        LaunchedEffect(selectedAssetId, photoOpen) {
            val reveal = wasPhoto
            wasPhoto = photoOpen
            val closedAssetId = previousSelection.takeIf { selectedAssetId == null }
            previousSelection = selectedAssetId
            if (closedAssetId != null) {
                // A page crossing can finish after Back. Wait for the target window and its viewport restoration.
                withFrameNanos { }
                if (reveal && !visible(grid, closedAssetId)) {
                    snapshotFlow { latest.loading }.first { !it }
                    withFrameNanos { }
                    withFrameNanos { }
                    if (!visible(grid, closedAssetId)) {
                        LibraryViewportIndex(latest.groups).indexOf(closedAssetId)?.let {
                            grid.scrollToItem(it)
                            withFrameNanos { }
                        }
                    }
                }
                val restored = visible(grid, closedAssetId) && tiles[closedAssetId]?.requestFocus() == true
                if (!restored) gridRequester.requestFocus()
            }
        }
    }

    private fun visible(grid: LazyGridState, assetId: Long): Boolean {
        val layout = grid.layoutInfo
        return layout.visibleItemsInfo.any {
            it.key == assetId && it.offset.y < layout.viewportEndOffset &&
                it.offset.y + it.size.height > layout.viewportStartOffset
        }
    }
}
