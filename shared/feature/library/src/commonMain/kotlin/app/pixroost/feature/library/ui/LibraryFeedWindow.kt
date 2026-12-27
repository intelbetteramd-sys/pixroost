package app.pixroost.feature.library.ui

import app.pixroost.feature.library.data.LibraryFeedDataSource
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryPage
import app.pixroost.library.domain.model.LibraryQuery
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Duration.Companion.milliseconds

/** The origin and number of successful page reads in the current window. */
internal data class LibraryFeedWindow(val start: Start = Start.Latest, val pages: Int = 1) {
    sealed interface Start {
        data object Latest : Start
        data class Month(val date: LocalDate?) : Start
        data class AtAsset(val cursor: LibraryCursor) : Start
    }

    suspend fun read(data: LibraryFeedDataSource, timeZone: TimeZone, query: LibraryQuery): LibraryPage {
        val firstPage = when (start) {
            Start.Latest -> data.getPage(PAGE_SIZE, null, timeZone, query)
            is Start.Month -> data.seekMonth(start.date, PAGE_SIZE, timeZone, query)
            is Start.AtAsset -> readAtAsset(start.cursor, data, timeZone, query)
        }
        if (pages == 1) return firstPage

        val fragments = firstPage.groups.toMutableList()
        var next = firstPage.nextCursor
        var remaining = pages - 1
        while (remaining > 0) {
            val cursor = next ?: break
            val page = data.getPage(PAGE_SIZE, cursor, timeZone, query)
            fragments.addAll(page.groups)
            next = page.nextCursor.takeUnless { it == cursor }
            remaining--
        }
        return LibraryPage(appendLibraryGroups(emptyList(), fragments), next)
    }

    private suspend fun readAtAsset(
        cursor: LibraryCursor,
        data: LibraryFeedDataSource,
        timeZone: TimeZone,
        query: LibraryQuery,
    ): LibraryPage {
        // getPage is exclusive. The next ID is an inclusive bound for the stored asset position.
        val takenAt = cursor.takenAt
        val before = when {
            cursor.assetId < Long.MAX_VALUE -> cursor.copy(assetId = cursor.assetId + 1)
            takenAt != null -> LibraryCursor(takenAt + 1.milliseconds, 1)
            else -> null
        }
        return if (before == null) {
            data.seekMonth(null, PAGE_SIZE, timeZone, query)
        } else {
            data.getPage(PAGE_SIZE, before, timeZone, query)
        }
    }

    companion object {
        const val PAGE_SIZE = 100
        const val MAX_PAGES = 3
        const val MAX_ITEMS = PAGE_SIZE * MAX_PAGES
        const val PREPEND_THRESHOLD = 20
    }
}
