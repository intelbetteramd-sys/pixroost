package app.pixroost.library.data

import androidx.room3.withReadTransaction
import app.pixroost.core.result.AppResult
import app.pixroost.database.PixroostDatabase
import app.pixroost.library.domain.model.LibraryAssetDetails
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryOriginal
import app.pixroost.library.domain.model.LibraryPage
import app.pixroost.library.domain.model.LibraryQuery
import app.pixroost.library.domain.model.LibrarySourceSummary
import app.pixroost.library.domain.model.LibraryTimelineEntry
import app.pixroost.sources.api.domain.MediaSource
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/** Indexes configured sources and reads the device's unified media feed. */
class LibraryRepository(private val database: PixroostDatabase, clock: Clock) {
    private val synchronizer = LibrarySynchronizer(LibraryIndex(database), clock)
    private val syncMutex = Mutex()
    private val feed = LibraryFeed(database)
    private val details = LibraryDetails(database)

    /** Serializes indexing cycles in this repository. The caller owns the coroutine and source configuration. */
    suspend fun synchronize(source: MediaSource): AppResult<Unit> =
        syncMutex.withLock { synchronizer.synchronize(source) }

    /**
     * Reads at most [pageSize] logical items (1–200). Keep [timeZone] and [query] while appending pages.
     * Start again from a null [cursor] after invalidation to pick up changes before the previous position.
     */
    suspend fun getPage(
        pageSize: Int,
        cursor: LibraryCursor? = null,
        timeZone: TimeZone,
        query: LibraryQuery = LibraryQuery(),
    ): LibraryPage = feed.getPage(pageSize, cursor, timeZone, query)

    /** Lists occupied capture months newest first, followed by the undated group when present. */
    suspend fun getTimeline(timeZone: TimeZone, query: LibraryQuery = LibraryQuery()): List<LibraryTimelineEntry> =
        feed.getTimeline(timeZone, query)

    /**
     * Starts at the first matching item in [monthStart] or an older group. Pass null to start with undated items.
     * A non-null [monthStart] must be the first local day of its month.
     */
    suspend fun seekMonth(
        monthStart: LocalDate?,
        pageSize: Int,
        timeZone: TimeZone,
        query: LibraryQuery = LibraryQuery(),
    ): LibraryPage = feed.seekMonth(monthStart, pageSize, timeZone, query)

    /** Lists enabled sources in source ID order, including empty sources. */
    suspend fun getSources(): List<LibrarySourceSummary> =
        database.instanceIndexDao().getFeedSources().map(LibraryMappings::sourceSummary)

    /** Observes a consistent indexed snapshot of one asset, or null when the asset is absent. */
    fun observeDetails(assetId: Long): Flow<LibraryAssetDetails?> = observeInvalidation().map { details.read(assetId) }

    /** Observes the first eligible pinned original in instance ID order, or null when none is indexed. */
    fun observeOriginal(assetId: Long): Flow<LibraryOriginal?> = observeInvalidation().map {
        database.withReadTransaction {
            database.instanceIndexDao().getAccessibleOriginal(assetId)?.let { row ->
                LibraryOriginal(
                    assetId = row.assetId,
                    ref = RemoteRef(row.sourceId, row.remoteKey, row.revision),
                    type = LibraryMappings.mediaType(row.mediaType),
                    fileName = row.fileName?.takeIf { name -> name.isNotBlank() && name.none { it in "/\\:" } },
                )
            }
        }
    }.distinctUntilChanged()

    /** Emits on collection and when changes to feed tables are observed by Room. */
    fun observeInvalidation(): Flow<Unit> =
        database.invalidationTracker.createFlow("asset", "instance", "source").map { }
}
