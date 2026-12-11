package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryItem
import kotlinx.datetime.LocalDate

@Composable
internal fun LibraryFeedGrid(
    state: LibraryFeedState,
    columns: GridCells,
    grid: LazyGridState,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpen: ((LibraryItem) -> Unit)?,
    thumbnail: @Composable (LibraryItem, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
) {
    val gap = Arrangement.spacedBy(LibraryGridConstants.TILE_GAP)
    val loadMore by rememberUpdatedState(onLoadMore)
    LazyVerticalGrid(
        columns = columns,
        modifier = modifier,
        state = grid,
        contentPadding = PaddingValues(PixroostSpacing.space8),
        horizontalArrangement = gap,
        verticalArrangement = gap,
    ) {
        item(key = LibraryGridConstants.HEADER_KEY, span = { GridItemSpan(maxLineSpan) }) { header() }
        if (state.loading && state.groups.isEmpty()) {
            items(LibraryGridConstants.PLACEHOLDERS, contentType = { "placeholder" }) {
                Spacer(
                    Modifier.aspectRatio(1f)
                        .clip(PixroostTokens.shapes.small)
                        .background(PixroostTokens.colors.line),
                )
            }
        }
        val dateOccurrences = mutableMapOf<LocalDate?, Int>()
        state.groups.forEach { group ->
            val occurrence = dateOccurrences.getOrElse(group.date) { 0 }
            dateOccurrences[group.date] = occurrence + 1
            item(
                key = "feed-date-${group.date}-$occurrence",
                contentType = LibraryGridConstants.DATE_TYPE,
                span = { GridItemSpan(maxLineSpan) },
            ) {
                LibraryDayHeader(group.date, state.today)
            }
            items(group.items, key = LibraryItem::assetId, contentType = { LibraryGridConstants.MEDIA_TYPE }) { item ->
                LibraryTile(item = item, date = group.date, onOpen = onOpen, thumbnail = thumbnail)
            }
        }
        item(key = LibraryGridConstants.STATUS_KEY, span = { GridItemSpan(maxLineSpan) }) {
            LibraryFeedStatus(state, onRetry)
            if (state.hasMore && !state.loading && state.error == null) {
                LaunchedEffect(state.groups.lastOrNull()?.items?.lastOrNull()?.assetId) { loadMore() }
            }
        }
    }
}
