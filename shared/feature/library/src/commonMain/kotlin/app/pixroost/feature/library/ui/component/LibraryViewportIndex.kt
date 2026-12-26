package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.lazy.grid.LazyGridState
import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryDateGroup

internal class LibraryViewportIndex(groups: List<LibraryDateGroup>) {
    private val byIndex = buildMap {
        var index = LibraryGridConstants.HEADER_ITEMS
        groups.forEach { group ->
            index++
            group.items.forEach { item -> put(index++, LibraryCursor(item.takenAt, item.assetId)) }
        }
    }
    private val byId = byIndex.entries.associate { (index, cursor) -> cursor.assetId to index }

    fun indexOf(assetId: Long): Int? = byId[assetId]

    fun anchorAt(grid: LazyGridState): LibraryFeedAnchor? {
        if (grid.firstVisibleItemIndex == 0) return null

        val media = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key is Long }
        return media?.let { visible ->
            val offset = if (visible.index == grid.firstVisibleItemIndex) {
                grid.firstVisibleItemScrollOffset
            } else {
                -visible.offset.y
            }
            // The grid may still be displaying the previous layout while a new window is composed.
            val cursor = byId[visible.key as Long]?.let { byIndex[it] }
            cursor?.let { LibraryFeedAnchor(it, offset) }
        }
    }
}
