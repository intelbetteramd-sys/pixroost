package app.pixroost.library.domain.model

import app.pixroost.sources.api.domain.model.SourceKind

/** Indexed display metadata for one physical copy. */
data class LibraryCopyDetails(
    val instanceId: Long,
    val sourceId: Long,
    val sourceKind: SourceKind,
    val sourceTitle: String,
    val fileName: String?,
    val mimeType: String?,
    val sizeBytes: Long?,
    val quality: LibraryCopyQuality,
    val availability: LibraryCopyAvailability,
)
