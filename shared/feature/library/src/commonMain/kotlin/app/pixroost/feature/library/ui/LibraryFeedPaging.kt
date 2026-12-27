package app.pixroost.feature.library.ui

import app.pixroost.feature.library.data.LibraryFeedDataSource
import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryDateGroup
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.library.domain.model.LibraryPage
import app.pixroost.library.domain.model.LibraryQuery
import kotlinx.datetime.TimeZone

/** At most three pages stay in the published grid. Clip only the side opposite the requested edge. */
internal object LibraryFeedPaging {
    /** Recheck this condition after a revision change, not just when the footer appeared. */
    fun canAutoAppend(state: LibraryFeedState): Boolean {
        val size = state.groups.sumOf { it.items.size }
        val evicted = size + LibraryFeedWindow.PAGE_SIZE - LibraryFeedWindow.MAX_ITEMS
        val anchor = state.anchor?.cursor
        return evicted <= 0 || (
            anchor != null && state.groups.asSequence().flatMap { it.items.asSequence() }
                .take(evicted).none { it.assetId == anchor.assetId }
            )
    }

    fun approachingHead(state: LibraryFeedState, anchor: LibraryFeedAnchor?): Boolean {
        if (!state.canReturnToLatest || state.loading || state.error != null) return false
        val old = state.anchor?.cursor
        val current = anchor?.cursor
        val newer = when {
            old == null || current == null -> false
            old.takenAt == current.takenAt -> current.assetId > old.assetId
            else -> compareValues(current.takenAt, old.takenAt) > 0
        }
        return newer && nearHead(state, current)
    }

    private fun nearHead(state: LibraryFeedState, cursor: LibraryCursor?): Boolean =
        state.canReturnToLatest && state.groups.asSequence().flatMap { it.items.asSequence() }
            .take(LibraryFeedWindow.PREPEND_THRESHOLD).any { it.assetId == cursor?.assetId }

    private fun canExtend(state: LibraryFeedState, request: LibraryFeedLoad.Extend): Boolean = when {
        !request.automatic -> true
        request.newer -> nearHead(state, state.anchor?.cursor)
        else -> canAutoAppend(state)
    }

    suspend fun extend(
        loaded: LibraryFeedRead,
        request: LibraryFeedLoad.Extend,
        data: LibraryFeedDataSource,
        timeZone: TimeZone,
    ): LibraryFeedRead {
        val newer = request.newer
        if (!canExtend(loaded.state, request)) return loaded
        val query = LibraryQuery(loaded.state.filter)
        val limit = LibraryFeedWindow.PAGE_SIZE
        val first = loaded.state.groups.firstOrNull()?.items?.firstOrNull()
        val cursor = if (newer) first?.cursor() else loaded.next
        return when {
            cursor == null -> loaded
            newer -> prepend(loaded, data.getPreviousPage(limit, cursor, timeZone, query))
            else -> append(loaded, data.getPage(limit, cursor, timeZone, query))
        }
    }

    private fun append(loaded: LibraryFeedRead, page: LibraryPage): LibraryFeedRead {
        val merged = appendLibraryGroups(loaded.state.groups, page.groups)
        val excess = merged.sumOf { it.items.size } - LibraryFeedWindow.MAX_ITEMS
        val groups = if (excess > 0) clip(merged, excess, fromStart = true) else merged
        val start = if (excess > 0) {
            LibraryFeedWindow.Start.AtAsset(groups.first().items.first().cursor())
        } else {
            loaded.window.start
        }
        return loaded.copy(
            state = loaded.state.copy(
                groups = groups,
                canReturnToLatest = excess > 0 || loaded.state.canReturnToLatest,
            ),
            next = page.nextCursor.takeUnless { it == loaded.next },
            window = LibraryFeedWindow(start, (loaded.window.pages + 1).coerceAtMost(LibraryFeedWindow.MAX_PAGES)),
        )
    }

    private fun prepend(loaded: LibraryFeedRead, page: LibraryPage): LibraryFeedRead {
        val merged = appendLibraryGroups(page.groups, loaded.state.groups)
        val excess = merged.sumOf { it.items.size } - LibraryFeedWindow.MAX_ITEMS
        val groups = if (excess > 0) clip(merged, excess, fromStart = false) else merged
        val start = if (page.nextCursor == null) {
            LibraryFeedWindow.Start.Latest
        } else {
            LibraryFeedWindow.Start.AtAsset(groups.first().items.first().cursor())
        }
        return loaded.copy(
            state = loaded.state.copy(
                groups = groups,
                canReturnToLatest = page.nextCursor != null,
                startAtMonth = false,
            ),
            next = if (excess > 0) groups.last().items.last().cursor() else loaded.next,
            window = LibraryFeedWindow(start, (loaded.window.pages + 1).coerceAtMost(LibraryFeedWindow.MAX_PAGES)),
        )
    }

    private fun clip(groups: List<LibraryDateGroup>, excess: Int, fromStart: Boolean): List<LibraryDateGroup> {
        var remaining = excess
        val kept = (if (fromStart) groups else groups.asReversed()).mapNotNull { group ->
            val count = minOf(remaining, group.items.size)
            remaining -= count
            when (count) {
                0 -> group
                group.items.size -> null
                else -> group.copy(items = if (fromStart) group.items.drop(count) else group.items.dropLast(count))
            }
        }
        return if (fromStart) kept else kept.reversed()
    }

    private fun LibraryItem.cursor() = LibraryCursor(takenAt, assetId)
}
