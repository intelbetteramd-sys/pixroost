package app.pixroost.feature.library.ui

import app.pixroost.feature.library.data.LibraryFeedDataSource
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryPage
import app.pixroost.library.domain.model.LibraryPhotoNeighbours
import app.pixroost.library.domain.model.LibraryQuery
import app.pixroost.library.domain.model.LibrarySourceSummary
import app.pixroost.library.domain.model.LibraryTimelineEntry
import app.pixroost.sources.api.domain.model.SourceKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

internal class FakeLibraryFeedDataSource : LibraryFeedDataSource {
    val invalidations = MutableSharedFlow<Unit>(replay = 1).apply { tryEmit(Unit) }
    val pageCalls = mutableListOf<PageCall>()
    val seekCalls = mutableListOf<LocalDate?>()
    val timelines = mutableListOf<LibraryQuery>()
    var timeline = listOf(
        LibraryTimelineEntry(FeedTestData.february, 49_999, LibraryCursor(null, 1)),
        LibraryTimelineEntry(null, 1, LibraryCursor(null, 2)),
    )
    var sources = listOf(LibrarySourceSummary(1, SourceKind.DEVICE_GALLERY, "Gallery", 50_000))
    var readPage: suspend (LibraryCursor?, LibraryQuery) -> LibraryPage = { _, _ ->
        FeedTestData.page(FeedTestData.february, 1)
    }
    var readNewer: suspend (LibraryCursor, LibraryQuery) -> LibraryPage = { _, _ -> error("Unexpected prepend") }

    override suspend fun getPreviousPage(
        pageSize: Int,
        before: LibraryCursor,
        timeZone: TimeZone,
        query: LibraryQuery,
    ): LibraryPage = readNewer(before, query)

    var readMonth: suspend (LocalDate?) -> LibraryPage = { month -> FeedTestData.page(month, 2) }

    override fun observeInvalidation() = invalidations

    var neighbours: (LibraryCursor, LibraryQuery) -> Flow<LibraryPhotoNeighbours> = { _, _ ->
        flowOf(LibraryPhotoNeighbours(null, null))
    }

    override fun observePhotoNeighbours(cursor: LibraryCursor, query: LibraryQuery): Flow<LibraryPhotoNeighbours> =
        neighbours(cursor, query)

    override suspend fun getPage(
        pageSize: Int,
        cursor: LibraryCursor?,
        timeZone: TimeZone,
        query: LibraryQuery,
    ): LibraryPage {
        pageCalls.add(PageCall(pageSize, cursor, timeZone, query))
        return readPage(cursor, query)
    }

    override suspend fun getTimeline(timeZone: TimeZone, query: LibraryQuery): List<LibraryTimelineEntry> {
        timelines.add(query)
        return timeline
    }

    override suspend fun getSources(): List<LibrarySourceSummary> = sources

    override suspend fun seekMonth(
        monthStart: LocalDate?,
        pageSize: Int,
        timeZone: TimeZone,
        query: LibraryQuery,
    ): LibraryPage {
        seekCalls.add(monthStart)
        check(pageSize in 1..200)
        return readMonth(monthStart)
    }

    data class PageCall(val pageSize: Int, val cursor: LibraryCursor?, val timeZone: TimeZone, val query: LibraryQuery)
}
