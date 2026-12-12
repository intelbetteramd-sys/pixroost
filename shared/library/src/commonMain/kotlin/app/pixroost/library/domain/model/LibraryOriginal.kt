package app.pixroost.library.domain.model

import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef

/** An indexed original with a pinned source revision. Its live access still needs validation. */
data class LibraryOriginal(val assetId: Long, val ref: RemoteRef, val type: MediaType, val fileName: String?)
