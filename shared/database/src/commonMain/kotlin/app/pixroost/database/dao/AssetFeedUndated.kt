package app.pixroost.database.dao

/** The undated group count and its first ID in descending feed order. */
data class AssetFeedUndated(val itemCount: Long, val newestAssetId: Long?, val videoCount: Long)
