package app.pixroost.database.dao

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.SourceStatus
import kotlinx.coroutines.flow.Flow

/**
 * Connected sources. Deleting a source removes its copies and their queue rows (cascade),
 * but never touches the files themselves.
 */
@Dao
interface SourceDao {
    @Insert
    suspend fun insert(source: SourceEntity): Long

    @Update
    suspend fun update(source: SourceEntity)

    @Delete
    suspend fun delete(source: SourceEntity)

    @Query("SELECT * FROM source WHERE id = :id")
    suspend fun getById(id: Long): SourceEntity?

    @Query("SELECT * FROM source ORDER BY id")
    suspend fun getAll(): List<SourceEntity>

    @Query("SELECT * FROM source ORDER BY id")
    fun observeAll(): Flow<List<SourceEntity>>

    @Query("UPDATE source SET status = 'SYNCING' WHERE id = :id AND status != 'DISABLED'")
    suspend fun beginSync(id: Long): Int

    @Query("UPDATE source SET status = :status WHERE id = :id AND status = 'SYNCING'")
    suspend fun finishSyncStatus(id: Long, status: SourceStatus)

    /** Only the storage owner may recover interrupted scans, before restoring any connections. */
    @Query("UPDATE source SET status = 'ERROR' WHERE status = 'SYNCING'")
    suspend fun recoverInterruptedSyncs()

    @Query("UPDATE source SET sync_cursor = NULL WHERE id = :id AND sync_cursor IS NOT NULL")
    suspend fun clearSyncCursor(id: Long)

    @Query("UPDATE source SET sync_cursor = :cursor, last_sync_at = :syncedAt WHERE id = :id")
    suspend fun finishSync(id: Long, cursor: String?, syncedAt: Long)
}
