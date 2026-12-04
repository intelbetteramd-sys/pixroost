package app.pixroost.database

import androidx.room3.useWriterConnection
import app.pixroost.database.dao.AssetFeedQueryConstants
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AssetFeedQueryPlanTest {
    private val temporary = TemporaryDatabase()
    private val database = temporary.database

    @AfterTest
    fun tearDown() = temporary.close()

    @Test
    fun deepDatedRangeSeeksTheIndexWithoutSorting() = runTest {
        seed(captureTimeSql = "id")

        assertBoundedSeek(AssetFeedQueryConstants.DATED_BEFORE, listOf(1000, 200), bounds = "taken_at<?")
        val page = database.assetFeedDao().getDatedFeedPageBefore(limit = 200, beforeTakenAt = 1000)
        assertEquals((999L downTo 800L).toList(), page.map { it.id })
    }

    @Test
    fun deepEqualDateRangeSeeksTheIndexWithoutSorting() = runTest {
        seed(captureTimeSql = "100")

        assertBoundedSeek(
            AssetFeedQueryConstants.SAME_DATE_AFTER,
            listOf(100, 1000, 200),
            bounds = "taken_at=? AND id<?",
        )
        val page = database.assetFeedDao().getSameDateFeedPageAfter(limit = 200, afterTakenAt = 100, afterId = 1000)
        assertEquals((999L downTo 800L).toList(), page.map { it.id })
    }

    @Test
    fun deepUndatedRangeSeeksTheIndexWithoutSorting() = runTest {
        seed(captureTimeSql = "NULL")

        assertBoundedSeek(AssetFeedQueryConstants.UNDATED_PAGE, listOf(200), bounds = "taken_at=?")
        assertBoundedSeek(AssetFeedQueryConstants.UNDATED_AFTER, listOf(1000, 200), bounds = "taken_at=? AND id<?")
        val page = database.assetFeedDao().getUndatedFeedPageAfter(limit = 200, afterId = 1000)
        assertEquals((999L downTo 800L).toList(), page.map { it.id })
    }

    private suspend fun seed(captureTimeSql: String) {
        database.sourceDao().insert(source())
        temporary.execute(
            """
            WITH RECURSIVE sequence(id) AS (
                SELECT 1 UNION ALL SELECT id + 1 FROM sequence WHERE id < 50000
            )
            INSERT INTO asset (id, media_type, taken_at)
            SELECT id, 'PHOTO', $captureTimeSql FROM sequence
            """.trimIndent(),
        )
        temporary.execute(
            """
            INSERT INTO instance (asset_id, source_id, remote_key, quality, state, last_seen_at)
            SELECT id, 1, CAST(id AS TEXT), 'UNKNOWN', 'PRESENT', 0 FROM asset
            """.trimIndent(),
        )
    }

    private suspend fun assertBoundedSeek(sql: String, parameters: List<Long>, bounds: String) {
        val plan = database.useWriterConnection { connection ->
            connection.usePrepared("EXPLAIN QUERY PLAN $sql") { statement ->
                parameters.forEachIndexed { index, value -> statement.bindLong(index + 1, value) }
                buildList {
                    while (statement.step()) add(statement.getText(3))
                }
            }
        }
        assertTrue(plan.any { it == "SEARCH asset USING INDEX asset_taken_at ($bounds)" }, plan.toString())
        assertFalse(plan.any { it.startsWith("SCAN asset") }, plan.toString())
        assertFalse(plan.any { "TEMP B-TREE" in it }, plan.toString())
    }
}
