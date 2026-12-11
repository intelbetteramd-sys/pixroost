package app.pixroost.feature.library.ui

import app.pixroost.feature.library.data.LibraryFeedDataSource
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryQuery
import kotlinx.datetime.TimeZone

/** Rebase a displaced viewport with one bounded page instead of scanning all newly inserted media. */
internal suspend fun LibraryFeedRead.retainAnchor(
    previous: LibraryFeedState,
    data: LibraryFeedDataSource,
    timeZone: TimeZone,
    query: LibraryQuery,
): LibraryFeedRead {
    val anchor = previous.anchor
    val containsAnchor = state.groups.any { group -> group.items.any { it.assetId == anchor?.cursor?.assetId } }
    if (anchor == null || containsAnchor) return this

    val anchoredWindow = LibraryFeedWindow(LibraryFeedWindow.Start.AtAsset(anchor.cursor))
    val page = anchoredWindow.read(data, timeZone, query)
    val retained = anchor.takeIf {
        page.groups.any { group -> group.items.any { it.assetId == anchor.cursor.assetId } }
    }
    return LibraryFeedRead(state.copy(groups = page.groups, anchor = retained), page.nextCursor, anchoredWindow)
}
