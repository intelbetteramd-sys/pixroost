package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.Composable
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_date
import app.pixroost.feature.library.resources.feed_date_unknown
import app.pixroost.feature.library.resources.feed_month
import app.pixroost.feature.library.resources.feed_months
import app.pixroost.feature.library.resources.feed_months_day
import app.pixroost.feature.library.resources.feed_today
import app.pixroost.feature.library.resources.feed_yesterday
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

internal object LibraryDateText {
    @Composable
    fun day(date: LocalDate?, today: LocalDate? = null): String = when {
        date == null -> stringResource(Res.string.feed_date_unknown)

        today == date -> stringResource(Res.string.feed_today)

        today?.minus(1, DateTimeUnit.DAY) == date -> stringResource(Res.string.feed_yesterday)

        else -> {
            val name = stringArrayResource(Res.array.feed_months_day)[date.month.ordinal]
            stringResource(Res.string.feed_date, date.day, name, date.year)
        }
    }

    @Composable
    fun month(date: LocalDate?): String = if (date == null) {
        stringResource(Res.string.feed_date_unknown)
    } else {
        val name = stringArrayResource(Res.array.feed_months)[date.month.ordinal]
        stringResource(Res.string.feed_month, name, date.year)
    }
}
