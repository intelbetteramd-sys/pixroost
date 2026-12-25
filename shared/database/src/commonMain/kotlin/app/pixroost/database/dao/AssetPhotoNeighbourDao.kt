package app.pixroost.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.model.AssetFeedFilter

/** Read both directions in the same transaction as the selected asset's current position. */
@Dao
interface AssetPhotoNeighbourDao {
    @Query(AssetFeedQueryConstants.PREVIOUS_PHOTO)
    suspend fun getPreviousPhoto(takenAt: Long?, assetId: Long, filter: AssetFeedFilter, sourceId: Long?): AssetEntity?

    @Query(AssetFeedQueryConstants.NEXT_PHOTO)
    suspend fun getNextPhoto(takenAt: Long?, assetId: Long, filter: AssetFeedFilter, sourceId: Long?): AssetEntity?
}
