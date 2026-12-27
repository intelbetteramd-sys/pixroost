package app.pixroost.library.data

import app.pixroost.database.dao.AssetFeedCounts
import app.pixroost.database.dao.AssetFeedDao
import app.pixroost.database.dao.AssetFeedUndated
import app.pixroost.library.domain.LibraryConstants
import app.pixroost.library.domain.model.LibraryDateGroup
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

/** Access is serialized by LibraryFeedSummaries. */
internal class LibraryDayCounts(
    private val dao: AssetFeedDao,
    val timeZone: TimeZone,
    val selection: LibraryFeedSelection,
) {
    private val days = linkedMapOf<LocalDate, AssetFeedCounts>()
    private var undatedSummary: AssetFeedUndated? = null

    suspend fun undated(): AssetFeedUndated =
        undatedSummary ?: dao.getUndatedSummary(selection.kind, selection.sourceId).also { undatedSummary = it }

    private suspend fun day(date: LocalDate): AssetFeedCounts {
        val counts = days.remove(date) ?: countDay(date)
        days[date] = counts
        if (days.size > LibraryConstants.MAX_CACHED_DAYS) days.remove(days.keys.first())
        return counts
    }

    suspend fun attach(groups: List<LibraryDateGroup>): List<LibraryDateGroup> = groups.map { group ->
        val counts = group.date?.let { day(it) } ?: undated()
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
