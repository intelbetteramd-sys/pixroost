package app.pixroost.library.domain.model

import kotlinx.datetime.LocalDate

/** A capture day in the requested zone, or null for items with no capture timestamp. */
data class LibraryDateGroup(
    val date: LocalDate?,
    val items: List<LibraryItem>,
    /** Full count for this capture day under the current filter, not just this page's fragment. */
    val totalCount: Long? = null,
    val videoCount: Long? = null,
)
