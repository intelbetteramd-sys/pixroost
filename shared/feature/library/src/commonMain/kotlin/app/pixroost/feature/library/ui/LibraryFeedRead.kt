package app.pixroost.feature.library.ui

import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryCursor

internal data class LibraryFeedRead(
    val state: LibraryFeedState,
    val next: LibraryCursor?,
    val window: LibraryFeedWindow,
)
