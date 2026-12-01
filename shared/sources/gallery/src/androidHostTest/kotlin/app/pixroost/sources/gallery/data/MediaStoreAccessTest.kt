package app.pixroost.sources.gallery.data

import android.Manifest
import android.app.Application
import app.pixroost.sources.gallery.data.model.GalleryAccess
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class MediaStoreAccessTest {
    @Test
    fun `selection and image-only grants are limited and grants are rechecked after revocation`() {
        val app: Application = RuntimeEnvironment.getApplication()
        val shadow = shadowOf(app)
        shadow.denyPermissions(*MediaStoreAccess.requestedPermissions())
        assertFalse(MediaStoreAccess.current(app).canRead)

        shadow.grantPermissions(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        assertEquals(GalleryAccess(false, false, true), MediaStoreAccess.current(app))
        assertFalse(MediaStoreAccess.current(app).isFull)

        shadow.grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)
        assertFalse(MediaStoreAccess.current(app).isFull)
        shadow.grantPermissions(Manifest.permission.READ_MEDIA_VIDEO)
        assertTrue(MediaStoreAccess.current(app).isFull)

        shadow.denyPermissions(Manifest.permission.READ_MEDIA_IMAGES)
        assertFalse(MediaStoreAccess.current(app).isFull)
    }

    @Test
    @Config(sdk = [28])
    fun `legacy storage grant covers both media types without newer runtime permissions`() {
        val app: Application = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE)

        assertEquals(GalleryAccess(true, true, false), MediaStoreAccess.current(app))
        assertEquals(
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            MediaStoreAccess.requestedPermissions().toList(),
        )
    }

    @Test
    fun `Android 14 requests reselection and unredacted original access explicitly`() {
        val requested = MediaStoreAccess.requestedPermissions().toSet()
        assertTrue(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED in requested)
        assertTrue(Manifest.permission.ACCESS_MEDIA_LOCATION in requested)
        assertFalse(Manifest.permission.READ_EXTERNAL_STORAGE in requested)
    }
}
