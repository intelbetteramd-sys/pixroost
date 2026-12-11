package app.pixroost.feature.library.ui

import app.pixroost.feature.library.data.LibraryFeedDataSource
import app.pixroost.library.domain.model.LibraryQuery
import app.pixroost.library.domain.model.LibraryTimelineEntry
import kotlinx.datetime.TimeZone

internal suspend fun LibraryFeedRead.fallbackIfEmpty(
    timeline: List<LibraryTimelineEntry>,
    data: LibraryFeedDataSource,
    timeZone: TimeZone,
    query: LibraryQuery,
): LibraryFeedRead {
    if (state.groups.any { it.items.isNotEmpty() } || timeline.none { it.count > 0 }) return this

    val latest = LibraryFeedWindow()
    val page = latest.read(data, timeZone, query)
    return LibraryFeedRead(state.copy(groups = page.groups, anchor = null), page.nextCursor, latest)
}
