package app.pixroost.library.domain.model

import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef

/** A pinned viewer candidate. Reading source bytes requires live validation and does not prove quality. */
data class LibraryOriginal(val assetId: Long, val ref: RemoteRef, val type: MediaType, val fileName: String?)
