package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.sources.api.domain.OriginalSource
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.io.Buffer
import kotlinx.io.RawSource
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull

class FolderOriginalTest {
    @Test
    fun `viewer streams a recognized original at 64 MiB with no usable snapshot directory`() = runTest {
        FolderFixture().use { fixture ->
            // The folder provider classifies by extension. The decoder owns format validation.
            val path = fixture.root.resolve("large.png")
            createSizedPhoto(path, VIEWER_LIMIT)
            val mediaSource = source(fixture)
            val source: OriginalSource = mediaSource
            val unpinned = RemoteRef(1, "large.png")
            assertEquals(AppResult.Failure(UnsupportedOperationError()), mediaSource.validatePreview(unpinned))
            val ref = assertIs<AppResult.Success<RemoteRef>>(source.validateOriginal(unpinned, VIEWER_LIMIT)).value
            assertNotNull(ref.revision)
            val modified = Files.getLastModifiedTime(path)
            val property = NioFolderConstants.TEMP_DIRECTORY_PROPERTY
            val previous = System.getProperty(property)
            try {
                System.setProperty(property, fixture.root.resolve("missing-temp").toString())
                withContext(DefaultDispatcherProvider.io) {
                    val opened = source.openOriginal(ref, VIEWER_LIMIT)
                    assertIs<AppResult.Success<RawSource>>(opened).value.use { stream ->
                        assertEquals(VIEWER_LIMIT, drain(stream))
                    }
                    assertEquals(AppResult.Success(ref), source.validateOriginal(ref, VIEWER_LIMIT))
                }
            } finally {
                if (previous == null) System.clearProperty(property) else System.setProperty(property, previous)
            }
            assertEquals(listOf(path), Files.newDirectoryStream(fixture.root).use { it.toList() })
            assertEquals(VIEWER_LIMIT, Files.size(path))
            assertEquals(modified, Files.getLastModifiedTime(path))
        }
    }

    @Test
    fun `viewer rejects an original over 64 MiB`() = runTest {
        FolderFixture().use { fixture ->
            createSizedPhoto(fixture.root.resolve("too-large.png"), VIEWER_LIMIT + 1)
            val source = source(fixture)
            val ref = RemoteRef(1, "too-large.png")
            val unsupported = AppResult.Failure(UnsupportedOperationError())
            assertEquals(unsupported, source.validateOriginal(ref, VIEWER_LIMIT))
            assertEquals(unsupported, source.openOriginal(ref, VIEWER_LIMIT))
        }
    }

    @Test
    fun `same size and timestamp changes fail original validation even with a warm preview revision`() = runTest {
        FolderFixture().use { fixture ->
            val path = fixture.write("edited.png", "one")
            val source = source(fixture)
            val unpinned = RemoteRef(1, "edited.png")
            val pinned = assertIs<AppResult.Success<RemoteRef>>(source.validatePreview(unpinned)).value
            val modified = Files.getLastModifiedTime(path)
            Files.writeString(path, "two")
            Files.setLastModifiedTime(path, modified)

            val missing = AppResult.Failure(NotFoundError())
            assertEquals(missing, source.validateOriginal(pinned, VIEWER_LIMIT))
            assertEquals(missing, source.openOriginal(pinned, VIEWER_LIMIT))
        }
    }

    @Test
    fun `mixed bytes fail at EOF even when the pinned original is restored`() = runTest {
        FolderFixture().use { fixture ->
            val path = fixture.write("edited.png", "abc")
            val source = source(fixture)
            val unpinned = RemoteRef(1, "edited.png")
            val ref = assertIs<AppResult.Success<RemoteRef>>(source.validateOriginal(unpinned, VIEWER_LIMIT)).value
            val modified = Files.getLastModifiedTime(path)
            withContext(DefaultDispatcherProvider.io) {
                val opened = source.openOriginal(ref, VIEWER_LIMIT)
                assertIs<AppResult.Success<RawSource>>(opened).value.use { stream ->
                    val sink = Buffer()
                    assertEquals(1L, stream.readAtMostTo(sink, 1))
                    assertEquals('a'.code.toByte(), sink.readByte())
                    Files.writeString(path, "axy")
                    Files.setLastModifiedTime(path, modified)
                    assertEquals(2L, stream.readAtMostTo(sink, 2))
                    assertEquals('x'.code.toByte(), sink.readByte())
                    assertEquals('y'.code.toByte(), sink.readByte())
                    Files.writeString(path, "abc")
                    Files.setLastModifiedTime(path, modified)
                    assertEquals(AppResult.Success(ref), source.validateOriginal(ref, VIEWER_LIMIT))
                    assertFailsWith<NoSuchFileException> { stream.readAtMostTo(sink, 1) }
                    assertFailsWith<IllegalStateException> { stream.readAtMostTo(sink, 1) }
                }
            }
        }
    }

    @Test
    fun `growth during a read is rejected before delivering any more data`() = runTest {
        FolderFixture().use { fixture ->
            val path = fixture.write("growing.png", "abc")
            val source = source(fixture)
            withContext(DefaultDispatcherProvider.io) {
                val opened = source.openOriginal(RemoteRef(1, "growing.png"), 3)
                assertIs<AppResult.Success<RawSource>>(opened).value.use { stream ->
                    assertEquals(1L, stream.readAtMostTo(Buffer(), 1))
                    Files.writeString(path, "d", StandardOpenOption.APPEND)
                    val next = Buffer()
                    assertFailsWith<NoSuchFileException> { stream.readAtMostTo(next, 3) }
                    assertEquals(0L, next.size)
                }
            }
        }
    }

    @Test
    fun `persisted root identity rejects a replacement folder with a readable original`() = runTest {
        FolderFixture().use { fixture ->
            fixture.write("original.png", "original")
            val unpinned = RemoteRef(1, "original.png")
            val attached = source(fixture)
            assertIs<AppResult.Success<RemoteRef>>(attached.validateOriginal(unpinned, VIEWER_LIMIT))
            val oldIdentity = assertNotNull(attached.attachedRootIdentity)
            Files.move(fixture.root, fixture.outside.resolve("old-root"))
            fixture.write("original.png", "original")
            val replacement = source(fixture).validateOriginal(unpinned, VIEWER_LIMIT)
            val ref = assertIs<AppResult.Success<RemoteRef>>(replacement).value

            val restored = source(fixture, oldIdentity)
            val unavailable = AppResult.Failure(StorageError())
            assertEquals(unavailable, restored.validateOriginal(ref, VIEWER_LIMIT))
            assertEquals(unavailable, restored.openOriginal(ref, VIEWER_LIMIT))
            assertEquals(oldIdentity, restored.attachedRootIdentity)
        }
    }

    @Test
    fun `closed and cancelled streams cannot read more bytes`() = runTest {
        FolderFixture().use { fixture ->
            fixture.write("original.png", "original")
            val source = source(fixture)
            val ref = RemoteRef(1, "original.png")
            val stream = assertIs<AppResult.Success<RawSource>>(source.openOriginal(ref, VIEWER_LIMIT)).value
            withContext(DefaultDispatcherProvider.io) {
                stream.close()
                stream.close()
                assertFailsWith<IllegalStateException> { stream.readAtMostTo(Buffer(), 1) }
                launch(start = CoroutineStart.UNDISPATCHED) {
                    val opened = source.openOriginal(ref, VIEWER_LIMIT)
                    assertIs<AppResult.Success<RawSource>>(opened).value.use { active ->
                        assertEquals(1L, active.readAtMostTo(Buffer(), 1))
                        currentCoroutineContext().cancel()
                        assertFailsWith<CancellationException> { active.readAtMostTo(Buffer(), 1) }
                        assertFailsWith<IllegalStateException> { active.readAtMostTo(Buffer(), 1) }
                        assertFailsWith<CancellationException> { source.openOriginal(ref, VIEWER_LIMIT) }
                    }
                }
            }
        }
    }

    private fun drain(stream: RawSource): Long {
        val sink = Buffer()
        var total = 0L
        while (true) {
            val count = stream.readAtMostTo(sink, 64L * 1024)
            if (count < 0) break
            assertEquals(count, sink.size)
            total += count
            sink.clear()
        }
        return total
    }

    private fun createSizedPhoto(path: Path, size: Long) {
        Files.newByteChannel(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE).use { channel ->
            channel.position(size - 1)
            channel.write(ByteBuffer.wrap(byteArrayOf(42)))
        }
    }

    private fun source(fixture: FolderFixture, identity: String? = null): FolderMediaSource =
        FolderMediaSource(1, fixture.root, DefaultDispatcherProvider, identity)

    private companion object {
        const val VIEWER_LIMIT = 64L * 1024 * 1024
    }
}
