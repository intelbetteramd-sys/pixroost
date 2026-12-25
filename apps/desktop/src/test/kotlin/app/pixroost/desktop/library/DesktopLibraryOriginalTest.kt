package app.pixroost.desktop.library

import androidx.compose.ui.graphics.ImageBitmap
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.database.model.InstanceQuality
import app.pixroost.feature.library.data.OriginalPhotoLoader
import app.pixroost.sources.api.domain.OriginalSource
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.folder.data.FolderMediaSource
import app.pixroost.sources.previews.domain.PreviewSource
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DesktopLibraryOriginalTest {
    @Test
    fun `indexed JPEG and PNG decode from disk before and after restoring without a scan`() = runBlocking<Unit> {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.writePhoto("small.png")
            Files.write(fixture.root.resolve("portrait.jpg"), rotatedJpeg())
            fixture.withSession {
                folders.connect(fixture.root)
                refresh()
                assertNull(connections.state.value.error)
                verifyPhotos()
            }
            fixture.withSession {
                assertIs<AppResult.Success<Unit>>(folders.restore())
                verifyPhotos()

                val item = connections.repository.getPage(10, timeZone = TimeZone.UTC)
                    .groups.flatMap { it.items }.single { it.bestCopy.key == "portrait.jpg" }
                val pinned = assertNotNull(connections.repository.observeOriginal(item.assetId).first())
                Files.write(fixture.root.resolve("portrait.jpg"), rotatedJpeg(width = 32))
                val loader = OriginalPhotoLoader(connections.resolver, DefaultDispatcherProvider.io)
                assertIs<AppResult.Failure>(loader.load(pinned))
            }
        }
    }

    private suspend fun DesktopLibrarySourcesFixture.Session.verifyPhotos() {
        val page = connections.repository.getPage(10, timeZone = TimeZone.UTC)
        val items = page.groups.flatMap { it.items }
        assertEquals(listOf("portrait.jpg", "small.png"), items.map { it.bestCopy.key }.sorted())
        val id = database.sourceDao().getAll().single().id
        val folder = assertIs<FolderMediaSource>(connections.resolver.resolve(id))
        val guarded = object : OriginalSource by folder, PreviewSource {
            override suspend fun validatePreview(ref: RemoteRef) = folder.validatePreview(ref)

            override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): AppResult<ByteArray> =
                error("The viewer must not request a thumbnail")
        }
        val resolver = PreviewSourceResolver { sourceId ->
            guarded.takeIf { connections.resolver.resolve(sourceId) === folder }
        }
        val loader = OriginalPhotoLoader(resolver, DefaultDispatcherProvider.io)
        for (item in items) {
            val copy = assertNotNull(database.instanceDao().findBySourceAndKey(id, item.bestCopy.key))
            assertEquals(InstanceQuality.UNKNOWN, copy.quality)
            assertFalse(copy.revision.isNullOrBlank())
            val original = assertNotNull(connections.repository.observeOriginal(item.assetId).first())
            assertEquals(item.bestCopy, original.ref)
            assertEquals(copy.revision, original.ref.revision)
            val bitmap = assertIs<AppResult.Success<ImageBitmap>>(loader.load(original)).value
            val expected = if (original.ref.key == "portrait.jpg") 12 to 24 else 2 to 2
            assertEquals(expected, bitmap.width to bitmap.height)
        }
    }

    private fun rotatedJpeg(width: Int = 24): ByteArray {
        val output = ByteArrayOutputStream()
        check(ImageIO.write(BufferedImage(width, 12, BufferedImage.TYPE_INT_RGB), "jpeg", output))
        val jpeg = output.toByteArray()
        // Insert an EXIF orientation 6 (90 degrees clockwise) APP1 segment after JFIF.
        val end = 4 + (jpeg[4].toUByte().toInt() shl 8) + jpeg[5].toUByte().toInt()
        val exif = byteArrayOf(
            0xff.toByte(), 0xe1.toByte(), 0, 34, 69, 120, 105, 102, 0, 0,
            73, 73, 42, 0, 8, 0, 0, 0, 1, 0, 0x12, 1, 3, 0,
            1, 0, 0, 0, 6, 0, 0, 0, 0, 0, 0, 0,
        )
        return jpeg.copyOfRange(0, end) + exif + jpeg.copyOfRange(end, jpeg.size)
    }
}
