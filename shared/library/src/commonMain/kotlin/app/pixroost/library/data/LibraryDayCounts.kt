package app.pixroost.library.data

import app.pixroost.database.dao.AssetFeedCounts
import app.pixroost.database.dao.AssetFeedDao
import app.pixroost.library.domain.model.LibraryDateGroup
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

/** Count only the days in the bounded page, in the same read transaction as its items. */
internal class LibraryDayCounts(
    private val dao: AssetFeedDao,
    private val timeZone: TimeZone,
    private val selection: LibraryFeedSelection,
) {
    suspend fun attach(groups: List<LibraryDateGroup>): List<LibraryDateGroup> = groups.map { group ->
        val counts = group.date?.let { countDay(it) } ?: dao.getUndatedSummary(selection.kind, selection.sourceId)
            .let { AssetFeedCounts(it.itemCount, it.videoCount) }
        group.copy(totalCount = counts.totalCount, videoCount = counts.videoCount)
    }

    private suspend fun countDay(date: LocalDate): AssetFeedCounts {
        // The boundary helper also applies to a single date. An offset rollback across midnight
        // briefly returns to the preceding date, so a plain [start, nextStart) range is insufficient.
        val start = LibraryDateBoundary(date, timeZone)
        val end = LibraryDateBoundary(date.plus(1, DateTimeUnit.DAY), timeZone)
        var count = countRange(start.first, end.first - 1)
        start.rollback?.let { count = adjust(count, countRange(it.first, it.last), -1) }
        end.rollback?.let { count = adjust(count, countRange(it.first, it.last), 1) }
        return count
    }

    private suspend fun countRange(first: Long, last: Long): AssetFeedCounts =
        dao.getCountsInRange(first, last, selection.kind, selection.sourceId)

    private fun adjust(base: AssetFeedCounts, delta: AssetFeedCounts, sign: Int): AssetFeedCounts = AssetFeedCounts(
        base.totalCount + sign * delta.totalCount,
        base.videoCount + sign * delta.videoCount,
    )
}
