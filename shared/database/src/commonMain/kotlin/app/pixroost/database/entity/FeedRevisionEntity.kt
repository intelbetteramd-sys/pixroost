package app.pixroost.database.entity

import androidx.room3.Entity
import androidx.room3.PrimaryKey

/** Single row advanced in the transaction that changes the feed. Values are compared only for equality. */
@Entity(tableName = "feed_revision")
data class FeedRevisionEntity(@PrimaryKey val id: Long, val revision: Long)
