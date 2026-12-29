package app.pixroost.android.library

import android.app.Application
import android.content.Context
import app.pixroost.app.ui.firstrun.FirstRunStep
import app.pixroost.app.ui.firstrun.PartialGalleryAccess
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class GalleryFirstRunTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences(
        AndroidLibraryConstants.PERMISSIONS_PREFERENCES,
        Context.MODE_PRIVATE,
    )
    private var connections = 0
    private var requests = 0
    private var settings = 0
    private fun screen() = GalleryFirstRun(prefs) { connections++ }
    private fun GalleryFirstRun.next() = primary({ requests++ }, { settings++ })
    private fun asked() = prefs.edit().putBoolean(AndroidLibraryConstants.PERMISSIONS_REQUESTED, true).apply()

    @Test
    fun welcomeBackAndSkipNeverAskForAccess() {
        val flow = screen()
        flow.refresh(false, null, false)
        assertEquals(FirstRunStep.Welcome, flow.step)
        flow.next()
        assertEquals(FirstRunStep.Access, screen().step)
        flow.back()
        assertEquals(FirstRunStep.Welcome, screen().step)
        flow.next()
        flow.secondary { settings++ }
        assertNull(screen().step)
        assertEquals(0, requests + connections + settings)
    }

    @Test
    fun retryAndPermanentDenialAreExplicitAndSurviveRecreation() {
        val flow = screen()
        flow.next()
        flow.next()
        flow.next()
        assertTrue(flow.busy)
        assertEquals(1, requests)
        asked()
        flow.refresh(false, null, true)
        assertEquals(FirstRunStep.Denied, flow.step)
        flow.next()
        assertEquals(2, requests)
        val restored = screen()
        restored.refresh(false, null, false)
        assertEquals(FirstRunStep.Settings, restored.step)
        assertEquals(0, settings)
        restored.next()
        assertEquals(1, settings)
        restored.refresh(false, null, false)
        restored.secondary { settings++ }
        assertNull(screen().step)
        assertEquals(0, connections)
    }

    @Test
    fun limitedAccessAllowsContinuingWithoutAskingAgain() {
        val flow = screen()
        flow.next()
        flow.next()
        asked()
        val restored = screen()
        restored.refresh(true, PartialGalleryAccess.Selected, true)
        assertEquals(FirstRunStep.Limited, restored.step)
        restored.next()
        assertEquals(1, requests)
        assertEquals(1, connections)
        assertEquals(0, settings)
        assertNull(screen().step)
    }

    @Test
    fun returningFromSettingsRechecksPermissionAndConnectsOnce() {
        val flow = screen()
        flow.refresh(true, PartialGalleryAccess.Selected, true)
        flow.secondary { settings++ }
        flow.secondary { settings++ }
        assertEquals(1, settings)
        val restored = screen()
        restored.refresh(true, null, false)
        restored.refresh(true, null, false)
        assertEquals(1, connections)
        assertNull(restored.step)
        assertNull(screen().step)
    }

    @Test
    fun failedLaunchIsRecoverableAndDoesNotSaveAPermission() {
        val flow = screen()
        flow.next()
        flow.primary(flow::failed, { settings++ })
        assertFalse(flow.busy)
        assertTrue(flow.error)
        assertEquals(FirstRunStep.Access, screen().step)
        flow.next()
        assertFalse(flow.error)
        assertEquals(1, requests)
        asked()
        flow.refresh(true, null, false)
        assertNull(flow.step)
        assertEquals(1, connections)
        assertNull(screen().step)
    }

    @Test
    fun cancelledDialogAndRevokedSelectionDoNotGrantAccess() {
        val flow = screen()
        flow.next()
        flow.next()
        flow.refresh(false, null, false)
        assertEquals(FirstRunStep.Access, flow.step)
        assertFalse(flow.busy)
        flow.refresh(true, PartialGalleryAccess.Selected, true)
        asked()
        flow.refresh(false, null, true)
        assertEquals(FirstRunStep.Denied, flow.step)
        assertEquals(0, connections)
    }

    @Test
    fun earlierGalleryUsersGoDirectlyToTheFeed() {
        asked()
        val flow = screen()
        flow.refresh(false, null, false)
        assertNull(flow.step)
        assertEquals(0, requests + connections + settings)
    }
}
