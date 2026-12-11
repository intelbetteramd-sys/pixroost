package app.pixroost.library.domain.model

/** Keep the same query when continuing from a page cursor. */
data class LibraryQuery(val filter: LibraryFilter = LibraryFilter.All)
