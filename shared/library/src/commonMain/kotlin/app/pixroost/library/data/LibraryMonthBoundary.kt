package app.pixroost.library.data

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.offsetAt
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * A local month normally begins once. A rollback across midnight can briefly return to the previous month.
 * [rollback] records that extra interval of the previous month in epoch milliseconds.
 */
internal class LibraryMonthBoundary(date: LocalDate, timeZone: TimeZone) {
    val first = date.atStartOfDayIn(timeZone).toEpochMilliseconds()
    val rollback: LongRange? = findRollback(date, timeZone)

    private fun findRollback(date: LocalDate, timeZone: TimeZone): LongRange? {
        val nextDay = date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone)
        val laterMidnight = date.atTime(0, 0).toInstant(timeZone.offsetAt(nextDay)).toEpochMilliseconds()
        val rollsBackAcrossMidnight = laterMidnight > first &&
            Instant.fromEpochMilliseconds(laterMidnight - 1).toLocalDateTime(timeZone).date < date

        return if (rollsBackAcrossMidnight) {
            var low = first
            var high = laterMidnight
            val firstOffset = timeZone.offsetAt(Instant.fromEpochMilliseconds(first))
            while (high - low > 1) {
                val middle = low + (high - low) / 2
                if (timeZone.offsetAt(Instant.fromEpochMilliseconds(middle)) == firstOffset) {
                    low = middle
                } else {
                    high = middle
                }
            }
            high until laterMidnight
        } else {
            null
        }
    }
}
