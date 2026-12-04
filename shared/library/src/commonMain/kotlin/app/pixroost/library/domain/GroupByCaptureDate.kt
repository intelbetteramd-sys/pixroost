package app.pixroost.library.domain

import app.pixroost.library.domain.model.LibraryDateGroup
import app.pixroost.library.domain.model.LibraryItem
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

internal fun groupByCaptureDate(items: List<LibraryItem>, timeZone: TimeZone): List<LibraryDateGroup> =
    items.groupBy { it.takenAt?.toLocalDateTime(timeZone)?.date }
        .map { (date, dayItems) -> LibraryDateGroup(date, dayItems) }
