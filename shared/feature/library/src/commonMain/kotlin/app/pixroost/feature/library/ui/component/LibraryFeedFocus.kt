package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester

/** Keeps focus targets only while their tiles are composed. */
internal class LibraryFeedFocus {
    companion object {
        @Composable
        fun rememberFocus(selectedAssetId: Long?, grid: LazyGridState): LibraryFeedFocus {
            val focus = remember { LibraryFeedFocus() }
            focus.RestoreSelection(selectedAssetId, grid)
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
    private fun RestoreSelection(selectedAssetId: Long?, grid: LazyGridState) {
        var previousSelection by remember { mutableStateOf(selectedAssetId) }
        LaunchedEffect(selectedAssetId) {
            val closedAssetId = previousSelection.takeIf { selectedAssetId == null }
            previousSelection = selectedAssetId
            if (closedAssetId != null) {
                // Let the inspector leave composition and the feed finish its new layout first.
                withFrameNanos { }
                val layout = grid.layoutInfo
                val visible = layout.visibleItemsInfo.any {
                    it.key == closedAssetId && it.offset.y < layout.viewportEndOffset &&
                        it.offset.y + it.size.height > layout.viewportStartOffset
                }
                val restored = visible && tiles[closedAssetId]?.requestFocus() == true
                if (!restored) gridRequester.requestFocus()
            }
        }
    }
}
