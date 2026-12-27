package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.database.applyPixroostDefaults
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus
import app.pixroost.database.pixroostDatabaseBuilder
import app.pixroost.library.data.LibraryRepository
import app.pixroost.sources.api.domain.MediaSource
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import app.pixroost.sources.folder.data.ScanBenchmarkConstants.READ_SIZE
import app.pixroost.sources.folder.data.ScanBenchmarkConstants.SOURCE_ID
import app.pixroost.sources.folder.data.ScanBenchmarkConstants.WARMUP_SIZE
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import java.io.BufferedWriter
import java.io.File
import java.io.StringWriter
import java.lang.ref.Reference
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlin.time.measureTime
import kotlin.time.measureTimedValue

class ScanBenchmarkTest {
    private val enabled = System.getenv("PIXROOST_BENCHMARK") == "1" || System.getProperty("pixroost.benchmark") == "1"

    @Test
    fun `measure checkpoint heap and page sizes`() {
        if (!enabled) return
        report("sources").use { out ->
            out.appendLine(
                "source\titems\tchange_pct\tcycle\tmode\tpages\trows\tmax_page_rows\t" +
                    "baseline_bytes\tafter_gc_bytes\tretained_bytes\tpeak_sample_bytes",
            )
            StringWriter().buffered().use { warmup ->
                scan(warmup, WARMUP_SIZE, 1, "folder", SyntheticInventory::folder)
                scan(warmup, WARMUP_SIZE, 1, "gallery", SyntheticInventory::gallery)
            }
            for (size in ScanBenchmarkConstants.sizes) {
                for (percent in ScanBenchmarkConstants.percentages) {
                    scan(out, size, percent, "folder", SyntheticInventory::folder)
                    scan(out, size, percent, "gallery", SyntheticInventory::gallery)
                }
            }
        }
    }

    private fun scan(
        out: BufferedWriter,
        size: Int,
        percent: Int,
        name: String,
        create: (SyntheticInventory) -> MediaSource,
    ) {
        val inventory = SyntheticInventory(size, percent)
        val source = create(inventory)
        var cursor: SyncCursor? = null
        val baseline = ScanHeapProbe.afterGc()
        for (cycle in 0..ScanBenchmarkConstants.DELTAS) {
            inventory.cycle = cycle
            val stats = ScanPageStats(if (cycle == 0) SyncMode.FULL else SyncMode.DELTA)
            val peak = ScanHeapProbe().use { probe ->
                runBlocking {
                    source.changes(cursor).collect {
                        probe.sample()
                        stats.record(it)
                    }
                }
                probe.sample()
            }
            cursor = stats.finish(inventory.expectedRows)
            val live = ScanHeapProbe.afterGc()
            Reference.reachabilityFence(source)
            out.appendLine(
                "$name\t$size\t$percent\t$cycle\t${stats.mode}\t${stats.pages}\t${stats.rows}\t${stats.largest}\t" +
                    "$baseline\t$live\t${live - baseline}\t$peak",
            )
            out.flush()
        }
    }

    @Test
    fun `measure full indexing and reopen on disk`() {
        if (!enabled) return
        report("room").use { out ->
            out.appendLine(
                "items\tchange_pct\tcycle\tpages\tmax_page_rows\tmax_page_ns\tpages_ns\tfinish_ns\tsync_ns\t" +
                    "close_ns\treopen_ns\tfirst_read_ns",
            )
            StringWriter().buffered().use { indexOnce(it, WARMUP_SIZE, 1) }
            for (size in ScanBenchmarkConstants.sizes) {
                for (percent in ScanBenchmarkConstants.percentages) indexOnce(out, size, percent)
            }
        }
    }

    private fun indexOnce(out: BufferedWriter, size: Int, percent: Int) {
        val directory = Files.createTempDirectory("pixroost-scan").toFile()
        try {
            ScanHeapProbe.afterGc()
            runBlocking { index(out, directory, size, percent) }
            out.flush()
        } finally {
            check(directory.deleteRecursively())
        }
    }

    private suspend fun index(out: BufferedWriter, directory: File, size: Int, percent: Int) {
        val inventory = SyntheticInventory(size, percent)
        val source = TimedScanSource(inventory.folder())
        val database = open(directory)
        val closeNs: Long
        try {
            database.sourceDao().insert(
                SourceEntity(id = SOURCE_ID, kind = SourceKind.LOCAL_FOLDER, title = "Scan", status = SourceStatus.OK),
            )
            val repository = LibraryRepository(database, Clock.System)
            for (cycle in 0..ScanBenchmarkConstants.DELTAS) {
                inventory.cycle = cycle
                val sync = measureTimedValue { repository.synchronize(source) }
                assertIs<AppResult.Success<Unit>>(sync.value)
                val stats = source.stats
                stats.finish(inventory.expectedRows)
                val elapsed = sync.duration.inWholeNanoseconds
                out.append(
                    "$size\t$percent\t$cycle\t${stats.pages}\t${stats.largest}\t${source.maxPageNs}\t" +
                        "${source.writeNs}\t${elapsed - source.collectNs}\t$elapsed",
                )
                if (cycle < ScanBenchmarkConstants.DELTAS) out.appendLine("\t\t\t")
            }
        } finally {
            closeNs = measureTime { database.close() }.inWholeNanoseconds
        }
        val reopened = measureTimedValue { open(directory) }
        try {
            val repository = LibraryRepository(reopened.value, Clock.System)
            val read = measureTimedValue { repository.getPage(READ_SIZE, timeZone = TimeZone.UTC) }
            assertEquals(READ_SIZE, read.value.groups.sumOf { it.items.size })
            assertEquals(size, reopened.value.instanceDao().countBySource(SOURCE_ID))
            out.appendLine("\t$closeNs\t${reopened.duration.inWholeNanoseconds}\t${read.duration.inWholeNanoseconds}")
        } finally {
            reopened.value.close()
        }
    }

    private fun open(directory: File) = pixroostDatabaseBuilder(directory)
        .applyPixroostDefaults(DefaultDispatcherProvider)
        .build()

    private fun report(name: String): BufferedWriter {
        val file = File(ScanBenchmarkConstants.REPORTS, "$name.tsv")
        file.parentFile.mkdirs()
        return file.bufferedWriter()
    }
}
