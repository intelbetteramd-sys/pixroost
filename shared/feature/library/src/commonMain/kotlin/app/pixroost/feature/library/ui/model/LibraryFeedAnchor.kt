package app.pixroost.feature.library.ui.model

import app.pixroost.library.domain.model.LibraryCursor

/** Identity and pixel offset of the first visible media row. Retained while the section is absent. */
data class LibraryFeedAnchor(val cursor: LibraryCursor, val scrollOffset: Int)
