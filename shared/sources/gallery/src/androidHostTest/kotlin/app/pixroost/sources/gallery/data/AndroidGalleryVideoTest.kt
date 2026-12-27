package app.pixroost.sources.gallery.data

import android.Manifest
import android.app.Application
import android.content.pm.ProviderInfo
import android.os.ParcelFileDescriptor
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE, shadows = [GalleryVolumesShadow::class])
class AndroidGalleryVideoTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val file = File.createTempFile("pixroost-video-", ".mp4", app.cacheDir)
    private val provider = VideoMediaProvider(file)
    private val gateway = AndroidMediaStoreGateway(app, 1)
    private val ref = RemoteRef(1, "external_primary/video/42", "2:v1:5:null:null")

    @BeforeTest
    fun setUp() {
        shadowOf(app).denyPermissions(*MediaStoreAccess.requestedPermissions())
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.ACCESS_MEDIA_LOCATION)
        file.writeText("original")
        provider.mimeType = "video/mp4"
        provider.attachInfo(app, ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", provider)
    }

    @AfterTest
    fun tearDown() {
        provider.descriptors.forEach { it.close() }
        file.delete()
    }

    @Test
    fun `selected video transfers only the original format descriptor after two live queries`() = runTest {
        shadowOf(app).denyPermissions(Manifest.permission.READ_MEDIA_VIDEO)
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        val result = assertIs<AppResult.Success<ParcelFileDescriptor>>(gateway.openVideo(ref))
        assertEquals(2, provider.queries.size)
        assertEquals(1, provider.descriptors.size)
        ParcelFileDescriptor.AutoCloseInputStream(result.value).use {
            assertEquals("original", it.readBytes().decodeToString())
        }
        assertClosed()
    }

    @Test
    fun `wrong source key type MIME or revision never opens a descriptor`() = runTest {
        val invalidRefs = listOf(
            ref.copy(sourceId = 2),
            ref.copy(key = "content://media/42"),
            ref.copy(revision = null),
            ref.copy(revision = " "),
            ref.copy(revision = "stale"),
        )
        for (invalid in invalidRefs) {
            assertEquals(AppResult.Failure(NotFoundError()), gateway.openVideo(invalid))
        }
        val unsupported = AppResult.Failure(UnsupportedOperationError())
        assertEquals(unsupported, gateway.openVideo(ref.copy(key = "external_primary/image/42")))
        provider.mimeType = "image/png"
        assertEquals(unsupported, gateway.openVideo(ref))
        assertTrue(provider.descriptors.isEmpty())
    }

    @Test
    fun `location grant and video access are independent and selection can hide a row`() = runTest {
        val denied = AppResult.Failure(PermissionDeniedError())
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_MEDIA_LOCATION)
        assertEquals(denied, gateway.openVideo(ref))
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_MEDIA_LOCATION)
        provider.rowCount = 0
        assertEquals(AppResult.Failure(NotFoundError()), gateway.openVideo(ref))
        shadowOf(app).denyPermissions(Manifest.permission.READ_MEDIA_VIDEO)
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)
        assertEquals(denied, gateway.openVideo(ref))
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        assertEquals(denied, gateway.openVideo(ref))
        assertTrue(provider.descriptors.isEmpty())
    }

    @Test
    fun `revision change during open closes the descriptor`() = runTest {
        provider.onOriginal = { provider.generation++ }
        assertEquals(AppResult.Failure(NotFoundError()), gateway.openVideo(ref))
        assertClosed()
    }

    @Test
    fun `location revocation during final query closes the descriptor`() = runTest {
        provider.onMove = {
            if (provider.queries.size == 2) shadowOf(app).denyPermissions(Manifest.permission.ACCESS_MEDIA_LOCATION)
        }
        assertEquals(AppResult.Failure(PermissionDeniedError()), gateway.openVideo(ref))
        assertClosed()
    }

    @Test
    fun `losing the selected item during open releases the original`() = runTest {
        shadowOf(app).denyPermissions(Manifest.permission.READ_MEDIA_VIDEO)
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        provider.onOriginal = { provider.rowCount = 0 }
        assertEquals(AppResult.Failure(PermissionDeniedError()), gateway.openVideo(ref))
        assertClosed()
    }

    @Test
    fun `original format failure never falls back to another stream`() = runTest {
        provider.onOriginal = { throw UnsupportedOperationException() }
        assertEquals(AppResult.Failure(UnsupportedOperationError()), gateway.openVideo(ref))
        assertTrue(provider.descriptors.isEmpty())
    }

    @Test
    fun `cancellation during original format acquisition releases the descriptor`() = runTest {
        lateinit var reader: Job
        provider.onOriginal = { reader.cancel() }
        reader = launch(start = CoroutineStart.LAZY) {
            gateway.openVideo(ref)
            error("Cancelled reader returned")
        }
        reader.start()
        reader.join()
        assertTrue(reader.isCancelled)
        assertClosed()
    }

    private fun assertClosed() {
        assertEquals(1, provider.descriptors.size)
        provider.descriptors.forEach { descriptor -> assertFailsWith<IllegalStateException> { descriptor.fd } }
        assertTrue(provider.cursors.all { it.isClosed })
    }
}
