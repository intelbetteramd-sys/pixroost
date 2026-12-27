package app.pixroost.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.model.SourceKind
import kotlinx.coroutines.flow.Flow

/** Logical photos and videos: the feed and the pHash work queue. */
@Dao
interface AssetDao {
    @Insert
    suspend fun insert(asset: AssetEntity): Long

    @Insert
    suspend fun insertNewAssets(assets: List<AssetEntity>): List<Long>

    /** Conservative fast-path guard. Any possible match goes through individual reconciliation. */
    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM instance WHERE source_id = :sourceId AND remote_key IN (:keys))
            OR EXISTS(SELECT 1 FROM instance WHERE sha256 IN (:hashes) AND state = 'PRESENT')
        """,
    )
    suspend fun hasIndexedCopies(sourceId: Long, keys: List<String>, hashes: List<ByteArray>): Boolean

    @Query(InstanceBestCopyQueryConstants.UPDATE_BEST)
    suspend fun refreshBestInstances(assetIds: List<Long>)

    @Update
    suspend fun update(asset: AssetEntity)

    @Query("SELECT * FROM asset WHERE id = :id")
    suspend fun getById(id: Long): AssetEntity?

    @Query("SELECT COUNT(*) FROM asset")
    fun observeCount(): Flow<Int>

    /** Assets the indexer has not hashed yet. */
    @Query("SELECT * FROM asset WHERE phash IS NULL ORDER BY id LIMIT :limit")
    suspend fun getWithoutPhash(limit: Int): List<AssetEntity>

    @Query("UPDATE asset SET phash = :phash, is_blank = :isBlank WHERE id = :id")
    suspend fun setPhash(id: Long, phash: Long, isBlank: Boolean)

    @Query("UPDATE asset SET best_instance_id = :instanceId WHERE id = :id AND best_instance_id IS NOT :instanceId")
    suspend fun setBestInstance(id: Long, instanceId: Long?)

    @Query(
        """
        SELECT instance.asset_id AS assetId, instance.source_id AS sourceId, instance.remote_key AS remoteKey,
            instance.revision, asset.media_type AS mediaType, instance.file_name AS fileName
        FROM instance JOIN source ON source.id = instance.source_id
        JOIN asset ON asset.id = instance.asset_id
        WHERE instance.asset_id = :assetId AND instance.state = 'PRESENT' AND instance.is_accessible = 1
            AND source.status != 'DISABLED'
            AND source.kind = :kind AND asset.media_type = 'VIDEO'
            AND instance.quality IN ('ORIGINAL', 'UNKNOWN')
            AND TRIM(instance.revision, char(9, 10, 11, 12, 13, 32)) != ''
        ORDER BY CASE WHEN instance.quality = 'ORIGINAL' THEN 0 ELSE 1 END, instance.id LIMIT 1
        """,
    )
    suspend fun getVideoCandidate(assetId: Long, kind: SourceKind): LibraryOriginalRow?
}
