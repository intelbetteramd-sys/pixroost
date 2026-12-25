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
    fun observePhotoNeighbours(cursor: LibraryCursor, query: LibraryQuery): Flow<LibraryPhotoNeighbours>

    suspend fun getPage(pageSize: Int, cursor: LibraryCursor?, timeZone: TimeZone, query: LibraryQuery): LibraryPage

    suspend fun getTimeline(timeZone: TimeZone, query: LibraryQuery): List<LibraryTimelineEntry>

    suspend fun seekMonth(monthStart: LocalDate?, pageSize: Int, timeZone: TimeZone, query: LibraryQuery): LibraryPage

    suspend fun getSources(): List<LibrarySourceSummary>

    /** Emits after subscription to request the initial read, then whenever library data is invalidated. */
    fun observeInvalidation(): Flow<Unit>
}
