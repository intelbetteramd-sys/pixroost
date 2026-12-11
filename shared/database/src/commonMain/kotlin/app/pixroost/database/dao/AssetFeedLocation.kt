package app.pixroost.database.dao

import app.pixroost.database.model.SourceKind

/** One row per asset and usable source. */
data class AssetFeedLocation(val assetId: Long, val sourceId: Long, val kind: SourceKind, val title: String)
