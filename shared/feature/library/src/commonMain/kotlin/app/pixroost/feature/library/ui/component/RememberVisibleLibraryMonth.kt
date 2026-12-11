package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import app.pixroost.library.domain.model.LibraryDateGroup
import kotlinx.datetime.LocalDate

/** Finds the month of the first visible grid entry, including date headers in the index. */
@Composable
internal fun rememberVisibleLibraryMonth(groups: List<LibraryDateGroup>, grid: LazyGridState): State<LocalDate?> {
    val starts = remember(groups) {
        var index = LibraryGridConstants.HEADER_ITEMS
        groups.map { group -> index.also { index += 1 + group.items.size } }
    }
    return remember(groups, grid, starts) {
        derivedStateOf {
            val hit = starts.binarySearch(grid.firstVisibleItemIndex)
            val index = if (hit >= 0) hit else (-hit - 2).coerceAtLeast(0)
            groups.getOrNull(index)?.date?.let { LocalDate(it.year, it.month, 1) }
        }
    }
}
