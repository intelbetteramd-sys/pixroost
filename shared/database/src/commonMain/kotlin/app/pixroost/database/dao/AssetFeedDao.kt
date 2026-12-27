package app.pixroost.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.model.AssetFeedFilter

/** Ordered feed ranges. Read adjacent ranges in one transaction to share a consistent snapshot. */
@Dao
interface AssetFeedDao {
    @Query("SELECT revision FROM feed_revision WHERE id = 1")
    suspend fun revision(): Long

    @Query(AssetFeedQueryConstants.FIRST_PAGE)
    suspend fun getFeedPage(
        limit: Int,
        filter: AssetFeedFilter = AssetFeedFilter.ALL,
        sourceId: Long? = null,
    ): List<AssetEntity>

    @Query(AssetFeedQueryConstants.SAME_DATE_AFTER)
    suspend fun getSameDateFeedPageAfter(
        limit: Int,
        afterTakenAt: Long,
        afterId: Long,
        filter: AssetFeedFilter = AssetFeedFilter.ALL,
        sourceId: Long? = null,
    ): List<AssetEntity>

    @Query(AssetFeedQueryConstants.DATED_BEFORE)
    suspend fun getDatedFeedPageBefore(
        limit: Int,
        beforeTakenAt: Long,
        filter: AssetFeedFilter = AssetFeedFilter.ALL,
        sourceId: Long? = null,
    ): List<AssetEntity>

    @Query(AssetFeedQueryConstants.UNDATED_PAGE)
    suspend fun getUndatedFeedPage(
        limit: Int,
        filter: AssetFeedFilter = AssetFeedFilter.ALL,
        sourceId: Long? = null,
    ): List<AssetEntity>

    @Query(AssetFeedQueryConstants.UNDATED_AFTER)
    suspend fun getUndatedFeedPageAfter(
        limit: Int,
        afterId: Long,
        filter: AssetFeedFilter = AssetFeedFilter.ALL,
        sourceId: Long? = null,
    ): List<AssetEntity>

    @Query(AssetFeedQueryConstants.NEWEST_DATED)
    suspend fun getNewestDatedPosition(filter: AssetFeedFilter, sourceId: Long?): AssetFeedPosition?

    @Query(AssetFeedQueryConstants.NEWEST_DATED_BEFORE)
    suspend fun getNewestDatedPositionBefore(
        beforeTakenAt: Long,
        filter: AssetFeedFilter,
        sourceId: Long?,
    ): AssetFeedPosition?

    @Query(AssetFeedQueryConstants.COUNT_IN_RANGE)
    suspend fun countInRange(startTakenAt: Long, throughTakenAt: Long, filter: AssetFeedFilter, sourceId: Long?): Long

    @Query(AssetFeedQueryConstants.UNDATED_SUMMARY)
    suspend fun getUndatedSummary(filter: AssetFeedFilter, sourceId: Long?): AssetFeedUndated

    @Query(AssetFeedQueryConstants.COUNTS_IN_RANGE)
    suspend fun getCountsInRange(
        startTakenAt: Long,
        throughTakenAt: Long,
        filter: AssetFeedFilter,
        sourceId: Long?,
    ): AssetFeedCounts
}
