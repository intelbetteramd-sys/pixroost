package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.test.runTest
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class FolderPreviewTest {
    @Test
    fun `subsampled JPEG respects the requested bound and its EXIF orientation`() = runTest {
        FolderFixture().use { fixture ->
            val file = fixture.root.resolve("rotate.jpg")
            val jpeg = jpeg(1600, 800)
            // JFIF APP0 must remain the first segment after SOI for ImageIO's metadata reader.
            val firstSegmentEnd = 4 + ((jpeg[4].toUByte().toInt() shl 8) or jpeg[5].toUByte().toInt())
            val rotated = jpeg.copyOfRange(0, firstSegmentEnd) +
                exifRotate90() + jpeg.copyOfRange(firstSegmentEnd, jpeg.size)
            Files.write(file, rotated)
            val source = source(fixture)
            val ref = source.batch().upserts.single().ref
            val bytes = assertIs<AppResult.Success<ByteArray>>(source.thumbnail(ref, 64)).value
            val image = ImageIO.read(bytes.inputStream())
            assertEquals(32, image.width)
            assertEquals(64, image.height)
        }
    }

    @Test
    fun `a warm validation reuses the fingerprint until a scan detects changed bytes`() = runTest {
        FolderFixture().use { fixture ->
            val file = fixture.root.resolve("same.jpg")
            val jpeg = jpeg(80, 40)
            Files.write(file, jpeg)
            val source = source(fixture)
            val old = source.batch().upserts.single().ref
            assertEquals(AppResult.Success(old), source.validatePreview(old))

            // A second SHA read would reject these in-place changed bytes even with the restored timestamp.
            val modified = Files.getLastModifiedTime(file)
            jpeg[jpeg.lastIndex - 3] = (jpeg[jpeg.lastIndex - 3].toInt() xor 1).toByte()
            Files.write(file, jpeg)
            Files.setLastModifiedTime(file, modified)
            assertEquals(AppResult.Success(old), source.validatePreview(old))
            val current = source.batch().upserts.single().ref
            assertNotEquals(old.revision, current.revision)
            assertEquals(AppResult.Failure(NotFoundError()), source.validatePreview(old))
            assertEquals(AppResult.Success(current), source.validatePreview(current))
        }
    }

    @Test
    fun `corrupt images and unsupported video or oversized originals have typed failures`() = runTest {
        FolderFixture().use { fixture ->
            fixture.write("broken.jpg", "invalid image")
            fixture.write("clip.mp4", "video")
            val large = fixture.root.resolve("large.jpg")
            Files.newByteChannel(large, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE).use { channel ->
                channel.position(FolderPreviewConstants.MAX_ORIGINAL_BYTES)
                channel.write(ByteBuffer.wrap(byteArrayOf(0)))
            }
            val source = source(fixture)
            val unsupported = AppResult.Failure(UnsupportedOperationError())
            assertEquals(AppResult.Failure(StorageError()), source.thumbnail(RemoteRef(1, "broken.jpg"), 64))
            assertEquals(unsupported, source.thumbnail(RemoteRef(1, "clip.mp4"), 64))
            assertEquals(unsupported, source.validatePreview(RemoteRef(1, "large.jpg")))
        }
    }

    private fun source(fixture: FolderFixture): FolderMediaSource =
        FolderMediaSource(1, fixture.root, DefaultDispatcherProvider)

    private suspend fun FolderMediaSource.batch(): ChangeBatch =
        assertIs<AppResult.Success<ChangeBatch>>(changes().single()).value

    private fun jpeg(width: Int, height: Int): ByteArray = ByteArrayOutputStream().use { output ->
        assertTrue(ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "jpeg", output))
        output.toByteArray()
    }

    private fun exifRotate90(): ByteArray = byteArrayOf(
        0xff.toByte(), 0xe1.toByte(), 0, 34,
        69, 120, 105, 102, 0, 0,
        73, 73, 42, 0, 8, 0, 0, 0,
        1, 0, 18, 1, 3, 0, 1, 0, 0, 0, 6, 0, 0, 0,
        0, 0, 0, 0,
    )
}
