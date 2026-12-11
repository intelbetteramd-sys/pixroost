package app.pixroost.database.dao

/** Position of the newest matching dated asset in a feed range. */
data class AssetFeedPosition(val assetId: Long, val takenAt: Long)
