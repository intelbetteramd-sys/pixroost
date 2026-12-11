package app.pixroost.database.dao

import app.pixroost.database.model.SourceKind

/** An enabled source and its number of individually visible logical assets. */
data class AssetFeedSource(val sourceId: Long, val kind: SourceKind, val title: String, val itemCount: Long)
