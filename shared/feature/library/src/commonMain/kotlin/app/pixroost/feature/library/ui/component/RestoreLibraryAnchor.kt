package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.lazy.grid.LazyGridState
import app.pixroost.feature.library.ui.model.LibraryFeedAnchor

/** Measure the new row before applying an offset captured with another grid density. */
internal suspend fun LazyGridState.restoreLibraryAnchor(target: Int, anchor: LibraryFeedAnchor) {
    scrollToItem(target)
    val rowHeight = layoutInfo.visibleItemsInfo.firstOrNull { it.key == anchor.cursor.assetId }?.size?.height ?: 0
    val offset = if (anchor.scrollOffset >= rowHeight) rowHeight / 2 else anchor.scrollOffset
    if (offset != 0) scrollToItem(target, offset)
}
