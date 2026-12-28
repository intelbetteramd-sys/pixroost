package app.pixroost.sources.gallery.data

import android.app.Application
import android.content.pm.ProviderInfo
import android.content.res.AssetFileDescriptor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.test.runTest
import kotlinx.io.buffered
import kotlinx.io.readString
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class AndroidGalleryPhotoDescriptorTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val file = File.createTempFile("photo", ".png", app.cacheDir)
    private val gateway = AndroidMediaStoreGateway(app, 1)
    private val ref = RemoteRef(1, "external_primary/image/42", "r1")
    private var descriptor: ParcelFileDescriptor? = null
    private var offset = 0L
    private var requests = 0

    @BeforeTest
    fun register() {
        file.writeText("original")
        val provider = object : RecordingMediaProvider() {
            override fun openTypedAssetFile(
                uri: Uri,
                mimeTypeFilter: String,
                opts: Bundle?,
                signal: CancellationSignal?,
            ): AssetFileDescriptor {
                requests++
                assertTrue(MediaStore.getRequireOriginal(uri))
                assertEquals(
                    Uri.parse("content://media/external_primary/images/media/42"),
                    uri.buildUpon().clearQuery().build(),
                )
                assertEquals(true, opts?.getBoolean(MediaStore.EXTRA_ACCEPT_ORIGINAL_MEDIA_FORMAT))
                assertNotNull(signal)
                val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                descriptor = fd
                return AssetFileDescriptor(fd, offset, file.length() - offset)
            }
        }
        provider.attachInfo(app, ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", provider)
    }

    @AfterTest
    fun release() {
        descriptor?.close()
        file.delete()
    }

    @Test
    fun `photo requests the original encoding on the first open`() = runTest {
        gateway.open(ref).buffered().use { assertEquals("original", it.readString()) }
        assertClosed()
    }

    @Test
    fun `photo rejects and closes a descriptor for only part of the asset`() = runTest {
        offset = 1L
        assertFailsWith<UnsupportedOperationException> { gateway.open(ref) }
        assertClosed()
    }

    private fun assertClosed() {
        assertEquals(1, requests)
        val fd = assertNotNull(descriptor)
        assertFailsWith<IllegalStateException> { fd.fd }
    }
}
