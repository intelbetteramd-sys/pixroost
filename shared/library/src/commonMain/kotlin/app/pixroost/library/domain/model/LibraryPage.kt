package app.pixroost.library.domain.model

/** Adjacent pages can contain parts of the same date group. A null cursor means the end of the feed. */
data class LibraryPage(val groups: List<LibraryDateGroup>, val nextCursor: LibraryCursor?)
