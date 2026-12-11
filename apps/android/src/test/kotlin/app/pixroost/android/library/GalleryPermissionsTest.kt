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
class GalleryPermissionsTest {
    @Test
    fun `selected access and access to only one media type allow explicit reselection`() {
        val application = RuntimeEnvironment.getApplication()
        val permissions = shadowOf(application)
        permissions.grantPermissions(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        assertTrue(GalleryPermissions.canRead(application))
        assertTrue(GalleryPermissions.isLimited(application))

        permissions.grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)
        assertTrue(GalleryPermissions.isLimited(application))

        permissions.grantPermissions(Manifest.permission.READ_MEDIA_VIDEO)
        assertFalse(GalleryPermissions.isLimited(application))

        permissions.denyPermissions(*GalleryPermissions.requested())
        assertFalse(GalleryPermissions.canRead(application))
        assertFalse(GalleryPermissions.isLimited(application))
    }

    @Test
    fun `feed requests do not include location metadata access`() {
        assertFalse(Manifest.permission.ACCESS_MEDIA_LOCATION in GalleryPermissions.requested())
        assertTrue(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED in GalleryPermissions.requested())
    }
}
