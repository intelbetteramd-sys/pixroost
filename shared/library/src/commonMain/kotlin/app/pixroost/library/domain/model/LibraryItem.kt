package app.pixroost.library.domain.model

import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlin.time.Instant

/** A logical item and a currently usable copy for reading its thumbnail or original. */
data class LibraryItem(
    val assetId: Long,
    val type: MediaType,
    val takenAt: Instant?,
    val width: Int?,
    val height: Int?,
    val durationMillis: Long?,
    val bestCopy: RemoteRef,
    val locations: List<LibraryLocation> = emptyList(),
)
