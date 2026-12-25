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

    @Query(InstanceBestCopyQueryConstants.PRESENT)
    suspend fun getBestPresentCopies(assetIds: List<Long>, sourceId: Long? = null): List<InstanceEntity>

    @Query(InstanceBestCopyQueryConstants.ACCESSIBLE)
    suspend fun getBestAccessibleCopies(assetIds: List<Long>, sourceId: Long?): List<InstanceEntity>

    @Query(
        """
        SELECT instance.asset_id AS assetId, instance.source_id AS sourceId, instance.remote_key AS remoteKey,
            instance.revision, asset.media_type AS mediaType, instance.file_name AS fileName
        FROM instance JOIN source ON source.id = instance.source_id
        JOIN asset ON asset.id = instance.asset_id
        WHERE instance.asset_id = :assetId AND instance.state = 'PRESENT' AND instance.is_accessible = 1
            AND source.status != 'DISABLED'
            AND (instance.quality = 'ORIGINAL' OR (
                instance.quality = 'UNKNOWN' AND asset.media_type = 'PHOTO'
                AND source.kind IN ('DEVICE_GALLERY', 'LOCAL_FOLDER')
            ))
            AND TRIM(instance.revision, char(9, 10, 11, 12, 13, 32)) != ''
        ORDER BY CASE WHEN instance.quality = 'ORIGINAL' THEN 0 ELSE 1 END, instance.id LIMIT 1
        """,
    )
    suspend fun getViewerCandidate(assetId: Long): LibraryOriginalRow?

    /** Includes every indexed copy of one asset, even when it cannot be read. */
    @Query(
        """
        SELECT instance.id AS instanceId, source.id AS sourceId, source.kind AS sourceKind,
            source.title AS sourceTitle, source.status AS sourceStatus, instance.file_name AS fileName,
            instance.mime_type AS mimeType, instance.size_bytes AS sizeBytes, instance.quality,
            instance.state, instance.is_accessible AS isAccessible
        FROM instance JOIN source ON source.id = instance.source_id
        WHERE instance.asset_id = :assetId
        ORDER BY instance.id
        """,
    )
    suspend fun getAssetCopies(assetId: Long): List<AssetCopyRow>

    @Query(
        """
        SELECT DISTINCT instance.asset_id AS assetId, source.id AS sourceId, source.kind, source.title
        FROM instance JOIN source ON source.id = instance.source_id
        WHERE instance.asset_id IN (:assetIds) AND instance.state = 'PRESENT'
            AND instance.is_accessible = 1 AND source.status != 'DISABLED'
        ORDER BY assetId, sourceId
        """,
    )
    suspend fun getPresentLocations(assetIds: List<Long>): List<AssetFeedLocation>

    @Query(
        """
        SELECT source.id AS sourceId, source.kind, source.title, (
            SELECT COUNT(DISTINCT instance.asset_id) FROM instance
            WHERE instance.source_id = source.id AND instance.state = 'PRESENT' AND instance.is_accessible = 1
        ) AS itemCount
        FROM source WHERE source.status != 'DISABLED'
        ORDER BY source.id
        """,
    )
    suspend fun getFeedSources(): List<AssetFeedSource>

    @Query(
        """
        SELECT id, asset_id AS assetId, remote_key AS remoteKey, state, is_accessible AS isAccessible
        FROM instance WHERE source_id = :sourceId AND remote_key > :afterKey
        ORDER BY remote_key LIMIT :limit
        """,
    )
    suspend fun getInventoryPage(sourceId: Long, afterKey: String, limit: Int): List<InstanceInventoryRow>

    @Query("UPDATE instance SET is_accessible = :accessible WHERE id IN (:ids)")
    suspend fun setAccessibility(ids: List<Long>, accessible: Boolean)

    @Query("UPDATE instance SET state = 'MISSING' WHERE state = 'PRESENT' AND id IN (:ids)")
    suspend fun markMissing(ids: List<Long>)
}
