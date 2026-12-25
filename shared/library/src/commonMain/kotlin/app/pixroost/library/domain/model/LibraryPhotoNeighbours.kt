package app.pixroost.library.domain.model

/** Photos immediately before (newer) and after (older) a feed position, or null at either end. */
data class LibraryPhotoNeighbours(val previous: LibraryItem?, val next: LibraryItem?)
