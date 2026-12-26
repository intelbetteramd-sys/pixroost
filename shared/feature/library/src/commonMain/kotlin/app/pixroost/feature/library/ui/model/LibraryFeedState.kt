package app.pixroost.feature.library.ui.model

import app.pixroost.core.result.AppError
import app.pixroost.library.domain.model.LibraryDateGroup
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibrarySourceSummary
import app.pixroost.library.domain.model.LibraryTimelineEntry
import kotlinx.datetime.LocalDate

data class LibraryFeedState(
    val groups: List<LibraryDateGroup> = emptyList(),
    val timeline: List<LibraryTimelineEntry> = emptyList(),
    val sources: List<LibrarySourceSummary> = emptyList(),
    val filter: LibraryFilter = LibraryFilter.All,
    val loading: Boolean = true,
    val error: AppError? = null,
    val hasMore: Boolean = false,
    val totalCount: Long = 0,
    val today: LocalDate? = null,
    val positionVersion: Long = 0,
    val startAtMonth: Boolean = false,
    val canReturnToLatest: Boolean = false,
    val anchor: LibraryFeedAnchor? = null,
    val selectedColumns: Int? = null,
    val windowVersion: Long = 0,
) {
    val filteredCount: Long get() = timeline.sumOf(LibraryTimelineEntry::count)
}
