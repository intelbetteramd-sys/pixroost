package app.pixroost.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import app.pixroost.database.entity.InstanceEntity
import app.pixroost.database.model.MediaType

/** Copy selection and reconciliation queries used by media library indexing. */
@Dao
interface InstanceIndexDao {
    @Query("SELECT EXISTS(SELECT 1 FROM instance WHERE asset_id = :assetId AND id != :instanceId)")
    suspend fun hasOtherCopies(assetId: Long, instanceId: Long): Boolean

    @Query(
        """
        SELECT instance.asset_id FROM instance
        JOIN asset ON asset.id = instance.asset_id
        WHERE instance.sha256 = :sha256 AND asset.media_type = :mediaType
            AND instance.state = 'PRESENT' AND (:excludedInstanceId IS NULL OR instance.id != :excludedInstanceId)
        ORDER BY instance.asset_id LIMIT 1
        """,
    )
    suspend fun findExactAsset(sha256: ByteArray, mediaType: MediaType, excludedInstanceId: Long?): Long?

    @Query(
        """
        SELECT instance.* FROM instance WHERE instance.id IN (
            SELECT (
                SELECT copy.id FROM instance AS copy
                JOIN source ON source.id = copy.source_id
                WHERE copy.asset_id = asset.id AND copy.state = 'PRESENT' AND source.status != 'DISABLED'
                ORDER BY CASE copy.quality WHEN 'ORIGINAL' THEN 0 WHEN 'UNKNOWN' THEN 1 ELSE 2 END, copy.id
                LIMIT 1
            )
            FROM asset WHERE asset.id IN (:assetIds)
        )
        """,
    )
    suspend fun getBestPresentCopies(assetIds: List<Long>): List<InstanceEntity>

    @Query(
        """
        SELECT * FROM instance
        WHERE source_id = :sourceId AND state = 'PRESENT' AND id > :afterId
        ORDER BY id LIMIT :limit
        """,
    )
    suspend fun getPresentBySource(sourceId: Long, afterId: Long, limit: Int): List<InstanceEntity>

    @Query("UPDATE instance SET state = 'MISSING' WHERE state = 'PRESENT' AND id IN (:ids)")
    suspend fun markMissing(ids: List<Long>)
}
