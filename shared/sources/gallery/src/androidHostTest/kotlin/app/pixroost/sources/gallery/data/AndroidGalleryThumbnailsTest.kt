package app.pixroost.sources.gallery.data

import android.app.Application
import android.content.pm.ProviderInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Point
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.os.Build
import app.pixroost.sources.api.domain.model.MediaType
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AndroidGalleryThumbnailsTest {
    @Test
    @Config(sdk = [29, 34])
    fun `modern loadThumbnail requests the provider size and closes its asset descriptor`() = runTest {
        withProvider(Bitmap.CompressFormat.PNG) { thumbnails, provider, _ ->
            val bytes = thumbnails.load(MediaStoreKey("external_primary", MediaType.PHOTO, 42), 64)
            assertDimensions(bytes, 64, 32)
            assertEquals(listOf(Point(64, 64)), provider.typedSizes)
            assertEquals(0, provider.fileRequests)
            assertTrue(provider.lastSignal != null)
            assertClosed(provider)
        }
    }

    @Test
    @Config(sdk = [29, 34])
    fun `cancelling during a modern provider open reaches its signal and releases the descriptor`() = runTest {
        withProvider(Bitmap.CompressFormat.PNG) { thumbnails, provider, _ ->
            lateinit var caller: Job
            var returned = false
            provider.onOpen = { caller.cancel() }
            caller = launch(start = CoroutineStart.LAZY) {
                thumbnails.load(MediaStoreKey("external_primary", MediaType.PHOTO, 42), 64)
                returned = true
            }
            caller.start()
            caller.join()
            assertTrue(caller.isCancelled)
            assertFalse(returned)
            assertTrue(checkNotNull(provider.lastSignal).isCanceled)
            assertClosed(provider)
        }
    }

    @Test
    @Config(sdk = [26, 28])
    fun `legacy photo opening samples the real JPEG and applies its EXIF rotation`() = runTest {
        withProvider(Bitmap.CompressFormat.JPEG) { thumbnails, provider, file ->
            ExifInterface(file.absolutePath).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                saveAttributes()
            }
            val bytes = thumbnails.load(MediaStoreKey("external", MediaType.PHOTO, 42), 64)
            assertDimensions(bytes, 32, 64)
            assertTrue(provider.typedSizes.isEmpty())
            assertEquals(1, provider.fileRequests)
            assertClosed(provider)
        }
    }

    @Test
    @Config(sdk = [26, 28])
    fun `legacy video selects the scaled or bounded frame branch and releases its descriptor`() = runTest {
        withProvider(Bitmap.CompressFormat.PNG) { thumbnails, provider, _ ->
            provider.onOpen = { descriptor ->
                val data = DataSource.toDataSource(descriptor.fileDescriptor, 0, Long.MAX_VALUE)
                val frame = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888)
                ShadowMediaMetadataRetriever.addMetadata(data, MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH, "640")
                ShadowMediaMetadataRetriever.addMetadata(data, MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT, "320")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    ShadowMediaMetadataRetriever.addScaledFrame(data, -1, 64, 64, frame)
                } else {
                    ShadowMediaMetadataRetriever.addFrame(data, -1, frame)
                }
            }
            val bytes = thumbnails.load(MediaStoreKey("external", MediaType.VIDEO, 42), 64)
            assertDimensions(bytes, 64, 32)
            assertEquals(1, provider.fileRequests)
            assertClosed(provider)
        }
    }

    private suspend fun withProvider(
        format: Bitmap.CompressFormat,
        block: suspend (AndroidGalleryThumbnails, ThumbnailMediaProvider, File) -> Unit,
    ) {
        val app: Application = RuntimeEnvironment.getApplication()
        val file = File.createTempFile("pixroost-thumbnail-", ".image", app.cacheDir)
        try {
            val bitmap = Bitmap.createBitmap(1280, 640, Bitmap.Config.ARGB_8888)
            try {
                file.outputStream().use { assertTrue(bitmap.compress(format, 100, it)) }
            } finally {
                bitmap.recycle()
            }
            val provider = ThumbnailMediaProvider(file)
            provider.attachInfo(app, ProviderInfo().apply { authority = "media" })
            ShadowContentResolver.registerProviderInternal("media", provider)
            block(AndroidGalleryThumbnails(app.contentResolver), provider, file)
        } finally {
            assertTrue(file.delete())
        }
    }

    private fun assertDimensions(bytes: ByteArray, width: Int, height: Int) {
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        try {
            assertEquals(width, decoded.width)
            assertEquals(height, decoded.height)
        } finally {
            decoded.recycle()
        }
    }

    private fun assertClosed(provider: ThumbnailMediaProvider) {
        assertTrue(provider.descriptors.isNotEmpty())
        provider.descriptors.forEach { descriptor ->
            assertFailsWith<IllegalStateException> { descriptor.fd }
        }
    }
}
