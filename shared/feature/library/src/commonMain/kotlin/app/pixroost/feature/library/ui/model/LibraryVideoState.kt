package app.pixroost.feature.library.ui.model

import app.pixroost.library.domain.model.LibraryItem

data class LibraryVideoState(
    val selectedItem: LibraryItem? = null,
    val fileName: String? = null,
    val loading: Boolean = false,
    val playing: Boolean = false,
    val ended: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long? = null,
    val seekable: Boolean = false,
    val aspectRatio: Float? = null,
    val failure: LibraryVideoFailure? = null,
)
