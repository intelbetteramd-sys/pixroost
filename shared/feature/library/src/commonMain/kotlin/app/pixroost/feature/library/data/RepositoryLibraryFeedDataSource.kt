package app.pixroost.feature.library.data

import app.pixroost.library.data.LibraryFeed
import app.pixroost.library.data.LibraryRepository
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryPage
import app.pixroost.library.domain.model.LibraryPhotoNeighbours
import app.pixroost.library.domain.model.LibraryQuery
import app.pixroost.library.domain.model.LibrarySourceSummary
import app.pixroost.library.domain.model.LibraryTimelineEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class RepositoryLibraryFeedDataSource private constructor(
    private val repository: LibraryRepository,
    private val feed: LibraryFeed,
) : LibraryFeedDataSource {
    constructor(repository: LibraryRepository) : this(repository, repository.feed)

    override suspend fun revision(): Long = repository.feedRevision()

    override fun forVersion(): LibraryFeedDataSource = RepositoryLibraryFeedDataSource(repository, feed.forVersion())

    override suspend fun <T> readSnapshot(block: suspend () -> T): T = feed.readSnapshot(block)

    override suspend fun getPreviousPage(
        pageSize: Int,
        before: LibraryCursor,
        timeZone: TimeZone,
        query: LibraryQuery,
    ): LibraryPage = feed.getPreviousPage(pageSize, before, timeZone, query)

    override fun observePhotoNeighbours(cursor: LibraryCursor, query: LibraryQuery): Flow<LibraryPhotoNeighbours> =
        repository.observePhotoNeighbours(cursor, query)

    override suspend fun getPage(
        pageSize: Int,
        cursor: LibraryCursor?,
        timeZone: TimeZone,
        query: LibraryQuery,
    ): LibraryPage = feed.getPage(pageSize, cursor, timeZone, query)

    override suspend fun getTimeline(timeZone: TimeZone, query: LibraryQuery): List<LibraryTimelineEntry> =
        feed.getTimeline(timeZone, query)

    override suspend fun seekMonth(
        monthStart: LocalDate?,
        pageSize: Int,
        timeZone: TimeZone,
        query: LibraryQuery,
    ): LibraryPage = feed.seekMonth(monthStart, pageSize, timeZone, query)

    override suspend fun getSources(): List<LibrarySourceSummary> = repository.getSources()

    override fun observeInvalidation(): Flow<Unit> = repository.observeInvalidation()
}
