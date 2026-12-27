package app.pixroost.feature.library.ui

import androidx.room3.useWriterConnection
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.applyPixroostDefaults
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus
import app.pixroost.database.pixroostDatabaseBuilder
import app.pixroost.feature.library.data.LibraryFeedDataSource
import app.pixroost.feature.library.data.RepositoryLibraryFeedDataSource
import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.library.data.LibraryRepository
import app.pixroost.library.domain.model.LibraryCursor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.TimeZone
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.measureTime

class FeedScaleTest {
    @Test
    fun deepUndatedWindow() = withIndex(SIZE) { database, queries, scope, data ->
        measureWindow(LibraryFeedController(data, scope, TimeZone.UTC), database, queries)
    }

    @Test
    fun appendBeforeRoomNotificationUsesTheNewRevision() = withIndex(102) { database, _, scope, data ->
        database.instanceIndexDao().setAccessibility(listOf(1L), accessible = false)
        val delayed = object : LibraryFeedDataSource by data {
            override fun observeInvalidation() = flowOf(Unit)
        }
        val controller = LibraryFeedController(delayed, scope, TimeZone.UTC)
        val initial = controller.state.first { !it.loading }
        assertEquals(101L, initial.totalCount)
        database.instanceIndexDao().setAccessibility(listOf(1L), accessible = true)
        controller.loadMore()
        val updated = controller.state.first { !it.loading && it.windowVersion > initial.windowVersion }
        assertEquals(102, updated.groups.single().items.size)
        assertEquals(102L, updated.groups.single().totalCount)
        assertEquals(102L, updated.totalCount)
        assertEquals(102L, updated.sources.single().itemCount)
    }

    private fun withIndex(
        size: Int,
        test: suspend (PixroostDatabase, FeedQueryCounter, CoroutineScope, LibraryFeedDataSource) -> Unit,
    ) = runBlocking {
        val directory = Files.createTempDirectory("pixroost-feed-scale-")
        val owner = SupervisorJob()
        val queries = FeedQueryCounter()
        val database = pixroostDatabaseBuilder(directory.toFile()).applyPixroostDefaults(DefaultDispatcherProvider)
            .setDriver(queries).build()
        try {
            seed(database, size)
            queries.reads.set(0)
            queries.summaries.set(0)
            val repository = LibraryRepository(database, Clock.System)
            val scope = CoroutineScope(owner + Dispatchers.Default)
            withTimeout(300_000) {
                test(database, queries, scope, RepositoryLibraryFeedDataSource(repository))
            }
        } finally {
            owner.cancelAndJoin()
            database.close()
            check(directory.toFile().deleteRecursively())
        }
    }

    private suspend fun measureWindow(feed: LibraryFeedController, database: PixroostDatabase, sql: FeedQueryCounter) {
        val pages = if (System.getenv("PIXROOST_BENCHMARK") == "1") 250 else 8
        var maxHeld = 0
        val scrolling = measureTime {
            repeat(pages) { index ->
                val expected = SIZE - (index + 1) * LibraryFeedWindow.PAGE_SIZE + 1L
                val page = feed.state.first { state ->
                    check(state.error == null)
                    !state.loading && state.groups.lastOrNull()?.items?.lastOrNull()?.assetId == expected
                }
                val items = page.groups.single().items
                maxHeld = maxOf(maxHeld, items.size)
                val anchor = LibraryFeedAnchor(LibraryCursor(null, expected + 8), 17)
                feed.updateViewport(anchor, page.windowVersion)
                feed.state.first { it.anchor == anchor }
                if (index + 1 < pages) feed.loadMore()
            }
        }
        val anchor = checkNotNull(feed.state.value.anchor)
        val reads = sql.reads.getAndSet(0)
        val summaries = sql.summaries.getAndSet(0)
        val refreshing = measureTime {
            database.instanceIndexDao().setAccessibility(listOf(1L), accessible = false)
            feed.state.first { state ->
                check(state.error == null)
                !state.loading && state.totalCount == SIZE - 1L
            }
        }
        val state = feed.state.value
        assertEquals(anchor, state.anchor)
        assertEquals(SIZE - 1L, state.groups.single().totalCount)
        assertTrue(state.groups.single().items.any { it.assetId == anchor.cursor.assetId })
        assertTrue(maxHeld <= LibraryFeedWindow.MAX_ITEMS)
        assertEquals(1, summaries)
        assertEquals(1, sql.summaries.get())
        assertTrue(sql.reads.get() <= 16, "Unbounded refresh: ${sql.reads.get()} SELECTs")
        val report = Files.createDirectories(Path.of("build/reports/feed-scale")).resolve("measurements.tsv")
        Files.writeString(
            report,
            "size\tpages\theld\treads\tsummaries\tms\trefreshReads\trefreshSummaries\trefreshMs\tanchor\n" +
                listOf(
                    SIZE, pages, maxHeld, reads, summaries, scrolling.inWholeMilliseconds,
                    sql.reads.get(), sql.summaries.get(), refreshing.inWholeMilliseconds, anchor,
                ).joinToString("\t"),
        )
        verifyReturn(feed, state.windowVersion)
    }

    private suspend fun verifyReturn(feed: LibraryFeedController, version: Long) {
        val first = feed.state.value.groups.single().items.first().assetId
        val anchor = LibraryFeedAnchor(LibraryCursor(null, first - 50), 17)
        feed.updateViewport(anchor, version)
        feed.state.first { it.anchor == anchor }
        feed.loadMore(newer = true)
        val newer = feed.state.first {
            check(it.error == null)
            !it.loading && it.windowVersion > version
        }
        assertEquals(anchor, newer.anchor)
        assertEquals(first + LibraryFeedWindow.PAGE_SIZE, newer.groups.single().items.first().assetId)
        assertEquals(LibraryFeedWindow.MAX_ITEMS, newer.groups.single().items.size)
        feed.selectFilter(newer.filter)
        val latest = feed.state.first {
            check(it.error == null)
            !it.loading && it.windowVersion > newer.windowVersion
        }
        assertEquals(SIZE.toLong(), latest.groups.single().items.first().assetId)
    }

    private suspend fun seed(database: PixroostDatabase, size: Int) {
        database.sourceDao().insert(
            SourceEntity(kind = SourceKind.LOCAL_FOLDER, title = "Folder", status = SourceStatus.OK),
        )
        database.useWriterConnection { connection ->
            connection.usePrepared(
                """
                WITH RECURSIVE seq(id) AS (SELECT 1 UNION ALL SELECT id + 1 FROM seq WHERE id < $size)
                INSERT INTO asset(id, media_type) SELECT id, 'PHOTO' FROM seq
                """.trimIndent(),
            ) { it.step() }
            connection.usePrepared(
                """
                INSERT INTO instance(asset_id, source_id, remote_key, quality, state, last_seen_at)
                SELECT id, 1, CAST(id AS TEXT), 'UNKNOWN', 'PRESENT', 0 FROM asset
                """.trimIndent(),
            ) { it.step() }
        }
    }

    private companion object {
        const val SIZE = 50_000
    }
}
