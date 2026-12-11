package app.pixroost.library.domain.model

import app.pixroost.sources.api.domain.model.SourceKind

/** A source with a usable copy. Its presence does not verify a keeper copy. */
data class LibraryLocation(val sourceId: Long, val kind: SourceKind, val title: String)
