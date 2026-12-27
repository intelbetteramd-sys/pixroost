package app.pixroost.feature.library.data

import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryPage
import app.pixroost.library.domain.model.LibraryPhotoNeighbours
import app.pixroost.library.domain.model.LibraryQuery
import app.pixroost.library.domain.model.LibrarySourceSummary
import app.pixroost.library.domain.model.LibraryTimelineEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

interface LibraryFeedDataSource {
    /** Read inside readSnapshot. Sources without a durable index rely on invalidation events. */
    suspend fun revision(): Long = 0

    /** Discard this view on invalidation, explicit refresh or filter change. */
    fun forVersion(): LibraryFeedDataSource = this

    /** Run sequential reads against one database snapshot. */
    suspend fun <T> readSnapshot(block: suspend () -> T): T = block()

    /** Returns newer items in feed order. Continue towards the head with the first item's cursor, if present. */
    suspend fun getPreviousPage(
        pageSize: Int,
        before: LibraryCursor,
        timeZone: TimeZone,
        query: LibraryQuery,
    ): LibraryPage = error("Previous pages are unsupported by this data source")

    fun observePhotoNeighbours(cursor: LibraryCursor, query: LibraryQuery): Flow<LibraryPhotoNeighbours>

    suspend fun getPage(pageSize: Int, cursor: LibraryCursor?, timeZone: TimeZone, query: LibraryQuery): LibraryPage

    suspend fun getTimeline(timeZone: TimeZone, query: LibraryQuery): List<LibraryTimelineEntry>

    suspend fun seekMonth(monthStart: LocalDate?, pageSize: Int, timeZone: TimeZone, query: LibraryQuery): LibraryPage

    suspend fun getSources(): List<LibrarySourceSummary>

    /** Emits after subscription to request the initial read, then whenever library data is invalidated. */
    fun observeInvalidation(): Flow<Unit>
}
