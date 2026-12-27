package app.pixroost.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.model.AssetFeedFilter

/** Ascending index ranges, starting with the closest match before the cursor in feed order. */
@Dao
interface AssetFeedPreviousDao {
    @Query(AssetFeedQueryConstants.SAME_DATE_NEWER)
    suspend fun getSameDateNewer(
        limit: Int,
        takenAt: Long?,
        assetId: Long,
        filter: AssetFeedFilter,
        sourceId: Long?,
    ): List<AssetEntity>

    @Query(AssetFeedQueryConstants.DATED_NEWER)
    suspend fun getDatedNewer(limit: Int, takenAt: Long, filter: AssetFeedFilter, sourceId: Long?): List<AssetEntity>

    @Query(AssetFeedQueryConstants.OLDEST_DATED)
    suspend fun getOldestDated(limit: Int, filter: AssetFeedFilter, sourceId: Long?): List<AssetEntity>
}
