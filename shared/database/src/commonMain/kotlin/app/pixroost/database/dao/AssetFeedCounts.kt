package app.pixroost.database.dao

/** Logical media counts, independent of how many physical copies or page fragments are loaded. */
data class AssetFeedCounts(val totalCount: Long, val videoCount: Long)
