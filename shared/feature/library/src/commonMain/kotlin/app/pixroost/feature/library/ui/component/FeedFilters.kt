package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.pixroost.designsystem.ui.component.LibraryFilters
import app.pixroost.designsystem.ui.model.LibrarySourceOption
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.designsystem.ui.model.LibraryFilter as DesignFilter

@Composable
internal fun FeedFilters(state: LibraryFeedState, onFilter: (LibraryFilter) -> Unit) {
    val selected = when (val filter = state.filter) {
        LibraryFilter.All -> DesignFilter.All
        LibraryFilter.NotOnComputer -> DesignFilter.NotOnComputer
        LibraryFilter.CloudOnly -> DesignFilter.CloudOnly
        LibraryFilter.Videos -> DesignFilter.Videos
        is LibraryFilter.AtSource -> DesignFilter.AtSource(filter.sourceId.toString())
    }
    val options = remember(state.sources) {
        state.sources.map {
            LibrarySourceOption(
                id = it.sourceId.toString(),
                name = it.title,
                count = it.itemCount.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
            )
        }
    }
    LibraryFilters(
        selected = selected,
        onSelect = { filter ->
            when (filter) {
                DesignFilter.All -> onFilter(LibraryFilter.All)
                DesignFilter.NotOnComputer -> onFilter(LibraryFilter.NotOnComputer)
                DesignFilter.CloudOnly -> onFilter(LibraryFilter.CloudOnly)
                DesignFilter.Videos -> onFilter(LibraryFilter.Videos)
                is DesignFilter.AtSource -> onFilter(LibraryFilter.AtSource(filter.sourceId.toLong()))
            }
        },
        sources = options,
        totalCount = state.totalCount.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
    )
}
