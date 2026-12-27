package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import kotlinx.coroutines.runBlocking
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.TimeSource
import kotlin.time.measureTime

/** Run explicitly with PIXROOST_BENCHMARK=1. The input exercises I/O only, not a decoder. */
class FolderVideoBenchmarkTest {
    @Test
    fun `measure first verification and positional reads`() {
        if (System.getenv("PIXROOST_BENCHMARK") != "1") return
        val report = Path.of("build/reports/folder-video.tsv")
        Files.createDirectories(report.parent)
        FolderFixture().use { fixture ->
            val file = fixture.root.resolve("large.mp4")
            val bytes = ByteArray(VideoBlockConstants.BYTES) { it.toByte() }
            Files.newOutputStream(file).use { output ->
                repeat(BLOCKS) { index ->
                    bytes[0] = index.toByte()
                    output.write(bytes)
                }
            }
            runBlocking {
                val snapshot = NioFolderFiles(1, fixture.root).scan()
                val source = FolderMediaSource(1, fixture.root, DefaultDispatcherProvider, snapshot.rootIdentity)
                val ref = snapshot.items.single().ref
                Files.newBufferedWriter(report).use { writer ->
                    writer.appendLine("bytes\tindex_ms\treads_ms\thash_bytes")
                    repeat(3) {
                        val start = TimeSource.Monotonic.markNow()
                        val result = source.withVideo(ref) { video ->
                            val elapsed = start.elapsedNow().inWholeMilliseconds
                            val reads = measureTime { verifyReads(video) }
                            val hashes = BLOCKS * VideoBlockConstants.DIGEST_BYTES
                            writer.appendLine("${video.size}\t$elapsed\t${reads.inWholeMilliseconds}\t$hashes")
                        }
                        assertIs<AppResult.Success<*>>(result)
                    }
                }
            }
        }
    }

    private fun verifyReads(video: FolderVideo) {
        val sink = ByteBuffer.allocate(64 * 1024)
        repeat(64) {
            val block = it * 37 % BLOCKS
            assertEquals(sink.capacity(), video.read(block.toLong() * VideoBlockConstants.BYTES, sink.clear()))
            assertEquals(block.toByte(), sink.get(0))
        }
    }

    private companion object {
        const val BLOCKS = 256
    }
}
