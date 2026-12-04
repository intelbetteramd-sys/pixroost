package app.pixroost.library.domain.model

import kotlinx.datetime.LocalDate

/** A capture day in the requested zone, or null for items with no capture timestamp. */
data class LibraryDateGroup(val date: LocalDate?, val items: List<LibraryItem>)
