package app.pixroost.android.library

import android.Manifest
import android.app.Application
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class GalleryOriginalPermissionTest {
    @Test
    fun `original metadata access is separate from the selected gallery permission`() {
        val application = RuntimeEnvironment.getApplication()
        val permissions = shadowOf(application)
        permissions.grantPermissions(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        assertTrue(GalleryPermissions.canRead(application))
        assertFalse(GalleryOriginalPermission.granted(application))
        permissions.grantPermissions(Manifest.permission.ACCESS_MEDIA_LOCATION)
        assertTrue(GalleryOriginalPermission.granted(application))
        permissions.denyPermissions(Manifest.permission.ACCESS_MEDIA_LOCATION)
        assertFalse(GalleryOriginalPermission.granted(application))
        assertTrue(GalleryPermissions.canRead(application))
        assertFalse(Manifest.permission.ACCESS_MEDIA_LOCATION in GalleryPermissions.requested())
    }

    @Test
    @Config(sdk = [28])
    fun `legacy Android does not request the newer metadata permission`() {
        assertTrue(GalleryOriginalPermission.granted(RuntimeEnvironment.getApplication()))
    }
}
