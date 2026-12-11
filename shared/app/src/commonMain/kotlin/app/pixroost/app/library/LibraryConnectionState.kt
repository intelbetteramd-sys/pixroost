package app.pixroost.app.library

import app.pixroost.core.result.AppError

/** Live connection work, separate from the feed's saved metadata and paging state. */
data class LibraryConnectionState(
    val isSynchronizing: Boolean = false,
    val connectedSources: Int = 0,
    val error: AppError? = null,
    val previewEpoch: Long = 0,
)
