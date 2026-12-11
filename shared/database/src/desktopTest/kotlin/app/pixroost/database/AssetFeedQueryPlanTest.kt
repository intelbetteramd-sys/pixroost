package app.pixroost.database

import androidx.room3.useWriterConnection
import app.pixroost.database.dao.AssetFeedQueryConstants
import app.pixroost.database.model.AssetFeedFilter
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

        assertBoundedSeek(AssetFeedQueryConstants.DATED_BEFORE, listOf(1000), bounds = "taken_at<?", limit = 200)
        val page = database.assetFeedDao().getDatedFeedPageBefore(limit = 200, beforeTakenAt = 1000)
        assertEquals((999L downTo 800L).toList(), page.map { it.id })
    }

    @Test
    fun deepEqualDateRangeSeeksTheIndexWithoutSorting() = runTest {
        seed(captureTimeSql = "100")

        assertBoundedSeek(
            AssetFeedQueryConstants.SAME_DATE_AFTER,
            listOf(100, 1000),
            bounds = "taken_at=? AND id<?",
            limit = 200,
        )
        val page = database.assetFeedDao().getSameDateFeedPageAfter(limit = 200, afterTakenAt = 100, afterId = 1000)
        assertEquals((999L downTo 800L).toList(), page.map { it.id })
    }

    @Test
    fun deepUndatedRangeSeeksTheIndexWithoutSorting() = runTest {
        seed(captureTimeSql = "NULL")

        assertBoundedSeek(AssetFeedQueryConstants.UNDATED_PAGE, emptyList(), bounds = "taken_at=?", limit = 200)
        assertBoundedSeek(
            AssetFeedQueryConstants.UNDATED_AFTER,
            listOf(1000),
            bounds = "taken_at=? AND id<?",
            limit = 200,
        )
        val page = database.assetFeedDao().getUndatedFeedPageAfter(limit = 200, afterId = 1000)
        assertEquals((999L downTo 800L).toList(), page.map { it.id })
    }

    @Test
    fun filteredMonthRangesUseTheCaptureIndex() = runTest {
        seed(captureTimeSql = "id")

        assertBoundedSeek(
            AssetFeedQueryConstants.NEWEST_DATED_BEFORE,
            listOf(1000),
            bounds = "taken_at<?",
            filter = AssetFeedFilter.AT_SOURCE,
            sourceId = 1,
        )
        assertBoundedSeek(
            AssetFeedQueryConstants.COUNT_IN_RANGE,
            listOf(800, 999),
            bounds = "taken_at>? AND taken_at<?",
            filter = AssetFeedFilter.AT_SOURCE,
            sourceId = 1,
        )
        val dao = database.assetFeedDao()
        assertEquals(999L, dao.getNewestDatedPositionBefore(1000, AssetFeedFilter.AT_SOURCE, 1)?.assetId)
        assertEquals(200L, dao.countInRange(800, 999, AssetFeedFilter.AT_SOURCE, 1))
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

    private suspend fun assertBoundedSeek(
        sql: String,
        range: List<Long>,
        bounds: String,
        limit: Long? = null,
        filter: AssetFeedFilter = AssetFeedFilter.ALL,
        sourceId: Long? = null,
    ) {
        val plan = database.useWriterConnection { connection ->
            connection.usePrepared("EXPLAIN QUERY PLAN $sql") { statement ->
                range.forEachIndexed { index, value -> statement.bindLong(index + 1, value) }
                statement.bindText(range.size + 1, filter.name)
                val sourceIndex = range.size + 2
                if (sourceId == null) statement.bindNull(sourceIndex) else statement.bindLong(sourceIndex, sourceId)
                limit?.let { statement.bindLong(sourceIndex + 1, it) }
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
