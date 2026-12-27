package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs

class FolderVideoTest {
    @Test
    fun `positional reads verify a whole block and return a short tail without any snapshot`() = runTest {
        FolderFixture().use { fixture ->
            val bytes = ByteArray(VideoBlockConstants.BYTES + 13) { it.toByte() }
            val path = Files.write(fixture.root.resolve("пример.mp4"), bytes)
            val (source, ref) = indexed(fixture)
            val result = source.withVideo(ref) { video ->
                assertEquals(bytes.size.toLong(), video.size)
                val target = ByteBuffer.allocate(16)
                val tail = VideoBlockConstants.BYTES.toLong()
                assertEquals(13, video.read(tail, target))
                assertEquals(2, video.read(tail - 2, target))
                assertEquals(1, video.read(3, target))
                assertContentEquals(bytes.takeLast(13).toByteArray() + byteArrayOf(-2, -1, 3), target.array())
                assertEquals(0, video.read(0, target))
                assertEquals(-1, video.read(video.size, target.clear()))
                assertEquals(-1, video.read(Long.MAX_VALUE, target))
                assertFailsWith<IllegalArgumentException> { video.read(-1, target) }
                assertEquals(listOf(path), Files.newDirectoryStream(fixture.root).use { it.toList() })
                video
            }
            val expired = assertIs<AppResult.Success<FolderVideo>>(result).value
            assertFailsWith<IOException> { expired.read(0, ByteBuffer.allocate(1)) }
            expired.close()
        }
    }

    @Test
    fun `same size and timestamp edits outside the requested range invalidate the entire block`() = runTest {
        FolderFixture().use { fixture ->
            val path = fixture.write("edited.mp4", "abcdef")
            val (source, ref) = indexed(fixture)
            val modified = Files.getLastModifiedTime(path)
            val result = source.withVideo(ref) { video ->
                val target = ByteBuffer.allocate(1)
                assertEquals(1, video.read(0, target))
                Files.writeString(path, "abcdeZ", StandardOpenOption.WRITE)
                Files.setLastModifiedTime(path, modified)
                assertFailsWith<IOException> { video.read(1, target.clear()) }
                assertEquals(0, target.position())
                assertFailsWith<IOException> { video.validate() }
            }
            assertIs<AppResult.Success<*>>(result)
            assertIs<AppResult.Failure>(source.withVideo(ref) { error("Stale revision delivered") })
        }
    }

    @Test
    fun `replacement and changed root invalidate even a paused video`() = runTest {
        for (root in listOf(false, true)) {
            FolderFixture().use { fixture ->
                val path = fixture.write("video.mp4", "abc")
                val (source, ref) = indexed(fixture)
                val result = source.withVideo(ref) { video ->
                    // Windows may refuse to rename a directory containing an open file. Move it out first.
                    val moved = Files.move(path, fixture.outside.resolve("old.mp4"))
                    if (root) {
                        Files.move(fixture.root, fixture.outside.resolve("old"))
                        Files.createDirectory(fixture.root)
                        Files.move(moved, path)
                    } else {
                        fixture.write("video.mp4", "abc")
                    }
                    assertFailsWith<IOException> { video.validate() }
                    assertFailsWith<IOException> { video.read(0, ByteBuffer.allocate(1)) }
                }
                assertIs<AppResult.Success<*>>(result)
                assertIs<AppResult.Failure>(source.withVideo(ref) { error("Replaced video") })
            }
        }
    }

    @Test
    fun `unbound foreign unpinned nonvideo and traversal requests never reach the consumer`() = runTest {
        FolderFixture().use { fixture ->
            fixture.write("local.mp4", "abc")
            val (source, ref) = indexed(fixture)
            val unbound = FolderMediaSource(1, fixture.root, DefaultDispatcherProvider)
            var seen = false
            assertIs<AppResult.Failure>(unbound.withVideo(ref) { seen = true })
            for (invalid in listOf(
                ref.copy(sourceId = 2),
                ref.copy(revision = null),
                ref.copy(revision = " "),
                ref.copy(revision = "changed"),
                ref.copy(key = "../local.mp4"),
                ref.copy(key = "local.png"),
            )) {
                assertIs<AppResult.Failure>(source.withVideo(invalid) { seen = true })
            }
            assertFalse(seen)
        }
    }

    @Test
    fun `cancelling the owner ends the lease without a final read`() = runTest {
        FolderFixture().use { fixture ->
            fixture.write("local.mp4", "abc")
            val (source, ref) = indexed(fixture)
            val opened = CompletableDeferred<FolderVideo>()
            val job = launch {
                val result = source.withVideo<Unit>(ref) { video ->
                    opened.complete(video)
                    awaitCancellation()
                }
                error("Unexpected open result: $result")
            }
            val video = opened.await()
            job.cancelAndJoin()
            assertFailsWith<IOException> { video.validate() }
        }
    }

    private suspend fun indexed(fixture: FolderFixture): Pair<FolderMediaSource, RemoteRef> {
        val scan = NioFolderFiles(1, fixture.root).scan()
        val source = FolderMediaSource(1, fixture.root, DefaultDispatcherProvider, scan.rootIdentity)
        return source to scan.items.single().ref
    }
}
