package app.pixroost.library.domain.model

import kotlinx.datetime.LocalDate

/**
 * An occupied capture month (null for items with no capture timestamp) and the position of its first asset.
 * Use the month with seekMonth to include that asset when opening a page.
 */
data class LibraryTimelineEntry(val monthStart: LocalDate?, val count: Long, val anchorCursor: LibraryCursor)
