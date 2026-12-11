package app.pixroost.library.domain.model

import app.pixroost.sources.api.domain.model.SourceKind

/** An enabled source and its number of logical items with a usable copy from that source. */
data class LibrarySourceSummary(val sourceId: Long, val kind: SourceKind, val title: String, val itemCount: Long)
