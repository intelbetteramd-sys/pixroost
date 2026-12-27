package app.pixroost.library.data

import androidx.room3.deferredTransaction
import androidx.room3.useReaderConnection
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.entity.AssetEntity
import app.pixroost.library.domain.groupByCaptureDate
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.library.domain.model.LibraryPage
import app.pixroost.library.domain.model.LibraryPhotoNeighbours
import app.pixroost.library.domain.model.LibraryQuery
import app.pixroost.library.domain.model.LibraryTimelineEntry
import app.pixroost.library.domain.validatePageSize
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Read-only feed. The repository's default instance never retains counts between calls. */
class LibraryFeed internal constructor(private val database: PixroostDatabase, cacheCounts: Boolean = false) {
    private val ranges = LibraryFeedRanges(database)
    private val summaries = LibraryFeedSummaries(database.assetFeedDao(), cacheCounts)
    private val dao = database.assetFeedDao()

    /** The caller must discard this view when the library changes. */
    fun forVersion(): LibraryFeed = LibraryFeed(database, cacheCounts = true)

    /** Room reuses the coroutine's reader. Avoid nested transactions for reads inside a snapshot. */
    suspend fun <T> readSnapshot(block: suspend () -> T): T = database.useReaderConnection { reader ->
        if (reader.inTransaction()) block() else reader.deferredTransaction { block() }
    }

    suspend fun getPreviousPage(
        pageSize: Int,
        before: LibraryCursor,
        timeZone: TimeZone,
        query: LibraryQuery,
    ): LibraryPage {
        val selection = LibraryFeedSelection(query.filter)
        return readPage(pageSize, timeZone, selection, reverse = true) { limit ->
            ranges.readNewer(limit, before, selection)
        }
    }

    suspend fun getPage(pageSize: Int, cursor: LibraryCursor?, timeZone: TimeZone, query: LibraryQuery): LibraryPage {
        val selection = LibraryFeedSelection(query.filter)
        return readPage(pageSize, timeZone, selection) { limit ->
            ranges.readAfter(limit, cursor, selection)
        }
    }

    internal suspend fun getPhotoNeighbours(cursor: LibraryCursor, query: LibraryQuery): LibraryPhotoNeighbours =
        readSnapshot {
            val (filter, sourceId) = LibraryFeedSelection(query.filter)
            val current = database.assetDao().getById(cursor.assetId)
            val takenAt = if (current == null) cursor.takenAt?.toEpochMilliseconds() else current.takenAt
            val neighbours = database.assetPhotoNeighbourDao()
            val previous = neighbours.getPreviousPhoto(takenAt, cursor.assetId, filter, sourceId)
            val next = neighbours.getNextPhoto(takenAt, cursor.assetId, filter, sourceId)
            val items = readItems(listOfNotNull(previous, next), sourceId).associateBy { it.assetId }
            LibraryPhotoNeighbours(previous?.let { items.getValue(it.id) }, next?.let { items.getValue(it.id) })
        }

    suspend fun seekMonth(
        monthStart: LocalDate?,
        pageSize: Int,
        timeZone: TimeZone,
        query: LibraryQuery,
    ): LibraryPage {
        require(monthStart == null || monthStart.day == 1) { "Month start must be the first day of a month" }
        val selection = LibraryFeedSelection(query.filter)
        return readPage(pageSize, timeZone, selection) { limit ->
            if (monthStart == null) {
                dao.getUndatedFeedPage(limit, selection.kind, selection.sourceId)
            } else {
                ranges.readBefore(limit, seekUpperBound(monthStart, timeZone, selection), selection)
            }
        }
    }

    suspend fun getTimeline(timeZone: TimeZone, query: LibraryQuery): List<LibraryTimelineEntry> = readSnapshot {
        val selection = LibraryFeedSelection(query.filter)
        val (filter, sourceId) = selection
        val dated = buildMap<LocalDate, LibraryTimelineEntry> {
            var newest = dao.getNewestDatedPosition(filter, sourceId)
            while (newest != null) {
                val takenAt = Instant.fromEpochMilliseconds(newest.takenAt)
                val date = takenAt.toLocalDateTime(timeZone).date
                val monthStart = LocalDate(date.year, date.month, 1)
                val start = segmentStart(monthStart, timeZone, newest.takenAt)
                val count = dao.countInRange(start, newest.takenAt, filter, sourceId)
                val entry = get(monthStart)
                    ?: LibraryTimelineEntry(monthStart, 0, LibraryCursor(takenAt, newest.assetId))
                put(monthStart, entry.copy(count = entry.count + count))
                newest = dao.getNewestDatedPositionBefore(start, filter, sourceId)
            }
        }
        val months = dated.entries.sortedByDescending { it.key }.map { it.value }
        val undated = summaries.read(timeZone, selection) { undated() }
        undated.newestAssetId?.let {
            months + LibraryTimelineEntry(null, undated.itemCount, LibraryCursor(null, it))
        } ?: months
    }

    private fun segmentStart(monthStart: LocalDate, timeZone: TimeZone, takenAt: Long): Long {
        val start = LibraryDateBoundary(monthStart, timeZone)
        val end = LibraryDateBoundary(monthStart.plus(1, DateTimeUnit.MONTH), timeZone)
        val openingRollback = start.rollback
        val closingRollback = end.rollback
        return when {
            closingRollback != null && takenAt in closingRollback -> closingRollback.first
            openingRollback != null && takenAt > openingRollback.last -> openingRollback.last + 1
            else -> start.first
        }
    }

    private suspend fun seekUpperBound(
        monthStart: LocalDate,
        timeZone: TimeZone,
        selection: LibraryFeedSelection,
    ): Long {
        val start = LibraryDateBoundary(monthStart, timeZone)
        val end = LibraryDateBoundary(monthStart.plus(1, DateTimeUnit.MONTH), timeZone)
        val openingRollback = start.rollback
        val closingRollback = end.rollback
        var bound = end.first
        if (closingRollback != null) {
            val resume = closingRollback.last + 1
            val newest = dao.getNewestDatedPositionBefore(resume, selection.kind, selection.sourceId)
            if (newest != null && newest.takenAt in closingRollback) bound = resume
        }
        if (openingRollback != null) {
            val newest = dao.getNewestDatedPositionBefore(bound, selection.kind, selection.sourceId)
            if (newest != null && newest.takenAt in openingRollback) {
                val earlier =
                    dao.getNewestDatedPositionBefore(openingRollback.first, selection.kind, selection.sourceId)
                if (earlier != null && earlier.takenAt >= start.first) bound = openingRollback.first
            }
        }
        return bound
    }

    private suspend fun readPage(
        pageSize: Int,
        timeZone: TimeZone,
        selection: LibraryFeedSelection,
        reverse: Boolean = false,
        readRows: suspend (Int) -> List<AssetEntity>,
    ): LibraryPage {
        validatePageSize(pageSize)
        return readSnapshot {
            val rows = readRows(pageSize + 1)
            val page = rows.take(pageSize)
            val items = readItems(if (reverse) page.asReversed() else page, selection.sourceId)
            val next = if (rows.size > pageSize) {
                val edge = if (reverse) items.first() else items.last()
                LibraryCursor(edge.takenAt, edge.assetId)
            } else {
                null
            }
            val groups = groupByCaptureDate(items, timeZone)
            val counted = summaries.read(timeZone, selection) { attach(groups) }
            LibraryPage(counted, next)
        }
    }

    private suspend fun readItems(rows: List<AssetEntity>, sourceId: Long?): List<LibraryItem> {
        if (rows.isEmpty()) return emptyList()
        val assetIds = rows.map { it.id }
        val index = database.instanceIndexDao()
        val copies = index.getBestAccessibleCopies(assetIds, sourceId).associateBy { it.assetId }
        val locations = index.getPresentLocations(assetIds).groupBy({ it.assetId }, LibraryMappings::location)
        return rows.map { LibraryMappings.item(it, copies.getValue(it.id), locations.getValue(it.id)) }
    }
}
