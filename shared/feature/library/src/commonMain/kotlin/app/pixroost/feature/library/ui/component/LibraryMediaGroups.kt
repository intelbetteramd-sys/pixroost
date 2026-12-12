package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import app.pixroost.library.domain.model.LibraryDateGroup
import app.pixroost.library.domain.model.LibraryItem
import kotlinx.datetime.LocalDate

internal fun LazyGridScope.libraryMediaGroups(
    groups: List<LibraryDateGroup>,
    today: LocalDate?,
    dateInset: Dp,
    onOpen: ((LibraryItem) -> Unit)?,
    thumbnail: @Composable (LibraryItem, Modifier) -> Unit,
    selectedAssetId: Long? = null,
    focus: LibraryFeedFocus? = null,
) {
    val dateOccurrences = mutableMapOf<LocalDate?, Int>()
    groups.forEach { group ->
        val occurrence = dateOccurrences.getOrElse(group.date) { 0 }
        dateOccurrences[group.date] = occurrence + 1
        item(
            key = "feed-date-${group.date}-$occurrence",
            contentType = LibraryGridConstants.DATE_TYPE,
            span = { GridItemSpan(maxLineSpan) },
        ) {
            LibraryDayHeader(
                group.date,
                today,
                totalCount = group.totalCount,
                videoCount = group.videoCount,
                horizontalInset = dateInset,
            )
        }
        items(group.items, key = LibraryItem::assetId, contentType = { LibraryGridConstants.MEDIA_TYPE }) { item ->
            LibraryTile(
                item = item,
                date = group.date,
                onOpen = onOpen,
                thumbnail = thumbnail,
                selected = item.assetId == selectedAssetId,
                focus = focus,
            )
        }
    }
}
