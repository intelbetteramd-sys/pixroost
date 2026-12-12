package app.pixroost.library.domain.model

import app.pixroost.sources.api.domain.model.MediaType
import kotlin.time.Instant

/** Indexed asset metadata, all known copies and an optional item for loading a preview. */
data class LibraryAssetDetails(
    val assetId: Long,
    val type: MediaType,
    val takenAt: Instant?,
    val width: Int?,
    val height: Int?,
    val durationMillis: Long?,
    val copies: List<LibraryCopyDetails>,
    val previewItem: LibraryItem?,
)
