package app.pixroost.feature.library.ui

import app.pixroost.feature.library.data.LibraryFeedDataSource
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryQuery
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

internal sealed interface LibraryFeedLoad {
    data class Refresh(
        val filter: LibraryFilter,
        val window: LibraryFeedWindow,
        val resetPosition: Boolean = false,
        val extend: Extend? = null,
    ) : LibraryFeedLoad
    data class Seek(val monthStart: LocalDate?) : LibraryFeedLoad
    data class Extend(
        val newer: Boolean,
        val next: LibraryCursor?,
        val origin: LibraryCursor?,
        val automatic: Boolean,
    ) : LibraryFeedLoad

    fun revalidate(state: LibraryFeedState, window: LibraryFeedWindow): LibraryFeedLoad = if (this is Extend) {
        val returnedToTop = origin != null && state.anchor == null
        Refresh(state.filter, window, extend = takeUnless { returnedToTop })
    } else {
        this
    }

    suspend fun read(
        data: LibraryFeedDataSource,
        timeZone: TimeZone,
        state: LibraryFeedState,
        previous: LibraryFeedWindow,
    ): LibraryFeedRead = when (this) {
        is Refresh -> refresh(data, timeZone, state)

        is Seek -> {
            Refresh(state.filter, LibraryFeedWindow(LibraryFeedWindow.Start.Month(monthStart)), resetPosition = true)
                .refresh(data, timeZone, state)
        }

        is Extend -> {
            val current = LibraryFeedRead(state, next, previous, state.anchor?.cursor)
            LibraryFeedPaging.extend(current, this, data, timeZone)
        }
    }

    private suspend fun Refresh.refresh(
        data: LibraryFeedDataSource,
        timeZone: TimeZone,
        state: LibraryFeedState,
    ): LibraryFeedRead {
        val query = LibraryQuery(filter)
        // Keep the selected filter's counts hot for the pages below.
        val unfiltered = if (filter == LibraryFilter.All) null else data.getTimeline(timeZone, LibraryQuery())
        val timeline = data.getTimeline(timeZone, query)
        val initialPage = window.read(data, timeZone, query)
        val initial = LibraryFeedRead(state.copy(groups = initialPage.groups), initialPage.nextCursor, window)
        val retained = if (resetPosition) initial else initial.retainAnchor(state, data, timeZone, query)
        val resolved = retained.fallbackIfEmpty(timeline, data, timeZone, query)
        val anchorLost = state.anchor != null && retained.state.anchor == null
        val reset = resetPosition || resolved.window != retained.window || anchorLost
        val firstId = resolved.state.groups.firstOrNull()?.items?.firstOrNull()?.assetId
        val anchored = resolved.window.start is LibraryFeedWindow.Start.AtAsset
        val loaded = resolved.state.copy(
            timeline = timeline,
            sources = data.getSources(),
            totalCount = (unfiltered ?: timeline).sumOf { it.count },
            positionVersion = if (reset) state.positionVersion + 1 else state.positionVersion,
            startAtMonth = resolved.window.start is LibraryFeedWindow.Start.Month,
            canReturnToLatest = anchored && firstId != timeline.firstOrNull()?.anchorCursor?.assetId,
            anchor = if (reset) null else resolved.state.anchor,
        )
        val fresh = resolved.copy(state = loaded, readFor = state.anchor?.cursor)
        return if (extend == null) fresh else LibraryFeedPaging.extend(fresh, extend, data, timeZone)
    }
}
