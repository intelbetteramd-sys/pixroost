package app.pixroost.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import app.pixroost.database.entity.AssetEntity

/** Ordered feed ranges. Read adjacent ranges in one transaction to share a consistent snapshot. */
@Dao
interface AssetFeedDao {
    @Query(AssetFeedQueryConstants.FIRST_PAGE)
    suspend fun getFeedPage(limit: Int): List<AssetEntity>

    @Query(AssetFeedQueryConstants.SAME_DATE_AFTER)
    suspend fun getSameDateFeedPageAfter(limit: Int, afterTakenAt: Long, afterId: Long): List<AssetEntity>

    @Query(AssetFeedQueryConstants.DATED_BEFORE)
    suspend fun getDatedFeedPageBefore(limit: Int, beforeTakenAt: Long): List<AssetEntity>

    @Query(AssetFeedQueryConstants.UNDATED_PAGE)
    suspend fun getUndatedFeedPage(limit: Int): List<AssetEntity>

    @Query(AssetFeedQueryConstants.UNDATED_AFTER)
    suspend fun getUndatedFeedPageAfter(limit: Int, afterId: Long): List<AssetEntity>
}
