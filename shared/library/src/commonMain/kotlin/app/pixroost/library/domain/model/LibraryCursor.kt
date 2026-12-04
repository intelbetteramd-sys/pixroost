package app.pixroost.library.domain.model

import kotlin.time.Instant

/** Position of the last asset read in descending capture-time and ID order. */
data class LibraryCursor(val takenAt: Instant?, val assetId: Long) {
    init {
        require(assetId > 0) { "Asset ID must be positive" }
    }
}
