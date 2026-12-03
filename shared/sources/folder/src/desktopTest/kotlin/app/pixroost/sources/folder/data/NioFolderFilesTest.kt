package app.pixroost.sources.folder.data

import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.MediaQuality
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.io.buffered
import kotlinx.io.readByteArray
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class NioFolderFilesTest {
    @Test
    fun `recursive scan maps supported extensions and reports the streaming SHA-256`() = runTest {
        FolderFixture().use { fixture ->
            val image = fixture.write("nested/IMAGE.JpG", "abc")
            val video = fixture.write("Clip.MOV", "movie")
            fixture.write("nested/notes.txt", "skip")
            val snapshot = NioFolderFiles(1, fixture.root).scan()
            val (movie, photo) = snapshot.items
            assertEquals(InventoryCoverage.COMPLETE, snapshot.coverage)

            assertEquals(
                listOf(video, image).map { fixture.root.relativize(it).toString() },
                snapshot.items.map { it.ref.key },
            )
            assertEquals(MediaType.VIDEO, movie.type)
            assertEquals("video/quicktime", movie.mimeType)
            assertEquals(MediaType.PHOTO, photo.type)
            assertEquals("IMAGE.JpG", photo.fileName)
            assertEquals("image/jpeg", photo.mimeType)
            assertEquals(3L, photo.sizeBytes)
            val modified = Files.getLastModifiedTime(image).toInstant()
            assertEquals(Instant.fromEpochSeconds(modified.epochSecond, modified.nano.toLong()), photo.modifiedAt)
            assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", photo.sha256)
            assertTrue(assertNotNull(photo.ref.revision).startsWith(assertNotNull(photo.sha256)))
            assertNull(photo.width)
            assertNull(photo.height)
            assertNull(photo.takenAt)
            assertNull(photo.inSharedFolder)
            assertEquals(MediaQuality.UNKNOWN, photo.quality)
            assertFalse(snapshot.toString().contains("IMAGE"))
            snapshot.rootIdentity?.let { assertFalse(snapshot.toString().contains(it)) }
        }
    }

    @Test
    fun `unchanged size and modification time cannot hide changed bytes`() = runTest {
        FolderFixture().use { fixture ->
            val image = fixture.write("original.png", "one")
            val files = NioFolderFiles(1, fixture.root)
            val before = files.scan().items.single()
            val modifiedAt = Files.getLastModifiedTime(image)
            Files.writeString(image, "two")
            Files.setLastModifiedTime(image, modifiedAt)
            val after = files.scan().items.single()

            assertEquals(before.sizeBytes, after.sizeBytes)
            assertEquals(before.modifiedAt, after.modifiedAt)
            assertNotEquals(before.sha256, after.sha256)
            assertNotEquals(before.ref.revision, after.ref.revision)
            assertFailsWith<NoSuchFileException> { files.open(before.ref) }
            files.open(after.ref).buffered().use { stream ->
                assertContentEquals("two".encodeToByteArray(), stream.readByteArray())
            }
        }
    }

    @Test
    fun `open returns independently positioned original streams across hash buffer boundaries`() = runTest {
        FolderFixture().use { fixture ->
            val path = fixture.write("original.webp", "")
            val bytes = ByteArray(150_000) { it.toByte() }
            Files.write(path, bytes)
            val files = NioFolderFiles(1, fixture.root)
            val ref = files.scan().items.single().ref

            files.open(ref).buffered().use { first ->
                assertEquals(bytes.first(), first.readByte())
                files.open(ref).buffered().use { second ->
                    assertContentEquals(bytes, second.readByteArray())
                }
                assertContentEquals(bytes.copyOfRange(1, bytes.size), first.readByteArray())
            }
        }
    }

    @Test
    fun `open preserves verified bytes when the original changes before either stream is read`() = runTest {
        FolderFixture().use { fixture ->
            val path = fixture.write("original.jpg", "")
            val original = ByteArray(150_000) { it.toByte() }
            val replacement = ByteArray(original.size) { (it + 1).toByte() }
            Files.write(path, original)
            val modifiedAt = Files.getLastModifiedTime(path)
            val files = NioFolderFiles(1, fixture.root)
            val ref = files.scan().items.single().ref

            files.open(ref).buffered().use { first ->
                files.open(ref).buffered().use { second ->
                    Files.write(path, replacement)
                    Files.setLastModifiedTime(path, modifiedAt)

                    assertEquals(original.first(), first.readByte())
                    assertContentEquals(original, second.readByteArray())
                    assertContentEquals(original.copyOfRange(1, original.size), first.readByteArray())
                    assertFailsWith<NoSuchFileException> { files.open(ref) }
                    val changedRef = files.scan().items.single().ref
                    files.open(changedRef).buffered().use { changed ->
                        assertContentEquals(replacement, changed.readByteArray())
                    }
                }
            }
            assertContentEquals(replacement, Files.readAllBytes(path))
            assertEquals(modifiedAt, Files.getLastModifiedTime(path))
        }
    }

    @Test
    fun `open rejects foreign sources and noncanonical or escaping keys`() = runTest {
        FolderFixture().use { fixture ->
            val image = fixture.write("inside/original.jpg", "original")
            val outside = Files.writeString(fixture.outside.resolve("private.jpg"), "private")
            fixture.write("inside/notes.txt", "unsupported")
            val files = NioFolderFiles(1, fixture.root)
            val ref = files.scan().items.single().ref
            val separator = fixture.root.fileSystem.separator
            val keys = listOf(
                image.toString(),
                outside.toString(),
                fixture.root.relativize(outside).toString(),
                "inside$separator.${separator}original.jpg",
                "inside$separator..${separator}${ref.key}",
                "inside${separator}${separator}original.jpg",
                "inside${separator}notes.txt",
                ".",
                "..",
                "bad\u0000.jpg",
            ) + if (separator == "\\") listOf("\\original.jpg", "C:original.jpg") else emptyList()

            assertFailsWith<NoSuchFileException> { files.open(ref.copy(sourceId = 2)) }
            for (key in keys) {
                assertFailsWith<NoSuchFileException> { files.open(RemoteRef(1, key)) }
            }
        }
    }

    @Test
    fun `native relative keys preserve literal backslashes on Unix`() = runTest {
        FolderFixture().use { fixture ->
            if (fixture.root.fileSystem.separator != "/") return@runTest
            val name = "literal\\name.jpg"
            fixture.write(name, "original")
            val files = NioFolderFiles(1, fixture.root)
            val ref = files.scan().items.single().ref

            assertEquals(name, ref.key)
            files.open(ref).buffered().use { stream ->
                assertContentEquals("original".encodeToByteArray(), stream.readByteArray())
            }
        }
    }

    @Test
    fun `missing root fails the scan`() = runTest {
        FolderFixture().use { fixture ->
            assertFailsWith<NoSuchFileException> { NioFolderFiles(1, fixture.root.resolve("missing")).scan() }
        }
    }

    @Test
    fun `cancelled scan and open preserve the original bytes and modification time`() = runTest {
        FolderFixture().use { fixture ->
            val image = fixture.write("original.jpg", "abc")
            val modifiedAt = Files.getLastModifiedTime(image)
            val files = NioFolderFiles(1, fixture.root)
            val ref = files.scan().items.single().ref
            var checked = false
            val job = launch(start = CoroutineStart.UNDISPATCHED) {
                currentCoroutineContext().cancel()
                assertFailsWith<CancellationException> { files.scan() }
                assertFailsWith<CancellationException> { files.open(ref) }
                checked = true
            }
            job.join()

            assertTrue(checked)
            assertEquals("abc", Files.readString(image))
            assertEquals(modifiedAt, Files.getLastModifiedTime(image))
        }
    }
}
