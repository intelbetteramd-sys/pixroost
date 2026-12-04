package app.pixroost.library.data

import androidx.room3.withReadTransaction
import app.pixroost.core.result.AppResult
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.entity.AssetEntity
import app.pixroost.library.domain.groupByCaptureDate
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryPage
import app.pixroost.library.domain.validatePageSize
import app.pixroost.sources.api.domain.MediaSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/** Indexes configured sources and reads the device's unified media feed. */
class LibraryRepository(private val database: PixroostDatabase, clock: Clock) {
    private val synchronizer = LibrarySynchronizer(LibraryIndex(database), clock)
    private val syncMutex = Mutex()

    /** Serializes indexing cycles in this repository. The caller owns the coroutine and source configuration. */
    suspend fun synchronize(source: MediaSource): AppResult<Unit> =
        syncMutex.withLock { synchronizer.synchronize(source) }

    /**
     * Reads at most [pageSize] logical items (1–200). Use the same [timeZone] while appending pages.
     * Start again from a null [cursor] after invalidation to pick up changes before the previous position.
     */
    suspend fun getPage(pageSize: Int, cursor: LibraryCursor? = null, timeZone: TimeZone): LibraryPage {
        validatePageSize(pageSize)
        val items = database.withReadTransaction {
            val rows = readRows(pageSize + 1, cursor)
            val copies = database.instanceIndexDao().getBestPresentCopies(rows.map { it.id }).associateBy { it.assetId }
            rows.map { LibraryMappings.item(it, copies.getValue(it.id)) }
        }

        val pageItems = items.take(pageSize)
        val next = if (items.size > pageSize) {
            pageItems.last().let { LibraryCursor(it.takenAt, it.assetId) }
        } else {
            null
        }
        return LibraryPage(groupByCaptureDate(pageItems, timeZone), next)
    }

    /** Emits on collection and when changes to feed tables are observed by Room. */
    fun observeInvalidation(): Flow<Unit> =
        database.invalidationTracker.createFlow("asset", "instance", "source").map { }

    /** Called inside getPage's read transaction so the dated/undated boundary shares one snapshot. */
    private suspend fun readRows(limit: Int, cursor: LibraryCursor?): List<AssetEntity> {
        val dao = database.assetFeedDao()
        val takenAt = cursor?.takenAt
        return when {
            cursor == null -> dao.getFeedPage(limit)

            takenAt == null -> dao.getUndatedFeedPageAfter(limit, cursor.assetId)

            else -> {
                val sameDate = dao.getSameDateFeedPageAfter(limit, takenAt.toEpochMilliseconds(), cursor.assetId)
                val dated = if (sameDate.size < limit) {
                    sameDate + dao.getDatedFeedPageBefore(limit - sameDate.size, takenAt.toEpochMilliseconds())
                } else {
                    sameDate
                }
                if (dated.size < limit) dated + dao.getUndatedFeedPage(limit - dated.size) else dated
            }
        }
    }
}
