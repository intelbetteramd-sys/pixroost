package app.pixroost.feature.library.ui

import app.pixroost.feature.library.data.LibraryFeedDataSource
import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryQuery
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

internal sealed interface LibraryFeedLoad {
    data class Refresh(val filter: LibraryFilter, val window: LibraryFeedWindow, val resetPosition: Boolean = false) :
        LibraryFeedLoad
    data class Seek(val monthStart: LocalDate?) : LibraryFeedLoad
    data class Append(val cursor: LibraryCursor) : LibraryFeedLoad

    suspend fun read(
        data: LibraryFeedDataSource,
        timeZone: TimeZone,
        state: LibraryFeedState,
        previous: LibraryFeedWindow,
        viewport: () -> LibraryFeedAnchor?,
    ): LibraryFeedRead = when (this) {
        is Refresh -> refresh(data, timeZone, state, viewport)

        is Seek -> {
            Refresh(state.filter, LibraryFeedWindow(LibraryFeedWindow.Start.Month(monthStart)), resetPosition = true)
                .refresh(data, timeZone, state, viewport)
        }

        is Append -> {
            val page = data.getPage(LibraryFeedWindow.PAGE_SIZE, cursor, timeZone, LibraryQuery(state.filter))
            LibraryFeedRead(
                state.copy(groups = appendLibraryGroups(state.groups, page.groups)),
                page.nextCursor.takeUnless { it == cursor },
                previous.copy(pages = previous.pages + 1),
            )
        }
    }

    private suspend fun Refresh.refresh(
        data: LibraryFeedDataSource,
        timeZone: TimeZone,
        state: LibraryFeedState,
        viewport: () -> LibraryFeedAnchor?,
    ): LibraryFeedRead = coroutineScope {
        val query = LibraryQuery(filter)
        val pageRead = async { window.read(data, timeZone, query) }
        val timelineRead = async { data.getTimeline(timeZone, query) }
        val sourcesRead = async { data.getSources() }
        val allRead = if (filter == LibraryFilter.All) {
            timelineRead
        } else {
            async {
                data.getTimeline(timeZone, LibraryQuery())
            }
        }
        val timeline = timelineRead.await()
        val initialPage = pageRead.await()
        val current = state.copy(anchor = viewport())
        val initial = LibraryFeedRead(current.copy(groups = initialPage.groups), initialPage.nextCursor, window)
        val retained = if (resetPosition) initial else initial.retainAnchor(current, data, timeZone, query)
        val resolved = retained.fallbackIfEmpty(timeline, data, timeZone, query)
        val anchorLost = current.anchor != null && retained.state.anchor == null
        val reset = resetPosition || resolved.window != retained.window || anchorLost
        val firstId = resolved.state.groups.firstOrNull()?.items?.firstOrNull()?.assetId
        val anchored = resolved.window.start is LibraryFeedWindow.Start.AtAsset
        val loaded = resolved.state.copy(
            timeline = timeline,
            sources = sourcesRead.await(),
            totalCount = allRead.await().sumOf { it.count },
            positionVersion = if (reset) state.positionVersion + 1 else state.positionVersion,
            startAtMonth = resolved.window.start is LibraryFeedWindow.Start.Month,
            canReturnToLatest = anchored && firstId != timeline.firstOrNull()?.anchorCursor?.assetId,
            anchor = if (reset) null else resolved.state.anchor,
        )
        resolved.copy(state = loaded, readFor = current.anchor?.cursor)
    }
}
