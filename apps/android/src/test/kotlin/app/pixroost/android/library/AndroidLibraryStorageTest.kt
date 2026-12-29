package app.pixroost.android.library

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.database.DatabaseConstants
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.applyPixroostDefaults
import app.pixroost.database.pixroostDatabaseBuilder
import app.pixroost.feature.library.ui.model.LibraryPhotoAccess
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
class AndroidLibraryStorageTest {
    @Test
    fun `overlapping activities share storage but not selection density or permissions`() = withProcess {
        val first = screen()
        val second = screen()
        val left = assertNotNull(first.model.runtime)
        val right = assertNotNull(second.model.runtime)
        assertSame(left.connections, right.connections)
        assertSame(left.imageLoader, right.imageLoader)
        assertNotSame(left.details, right.details)
        assertEquals(1, opens)

        val item = LibraryItem(1L, MediaType.PHOTO, null, null, null, null, RemoteRef(1L, "photo"))
        left.photo.open(item, LibraryPhotoAccess(), enabled = false)
        left.controller.selectDensity(3)
        left.controller.state.first { it.selectedColumns == 3 }
        assertEquals(item, left.photo.state.value.selectedItem)
        assertNull(right.photo.state.value.selectedItem)
        assertNull(right.controller.state.value.selectedColumns)

        shadowOf(application).denyPermissions(*GalleryPermissions.requested())
        first.model.onPermissionResult()
        assertTrue(first.model.permission.value.deniedByUser)
        assertFalse(second.model.permission.value.deniedByUser)
        assertNull(right.connections.state.value.error)

        shadowOf(application).grantPermissions(*GalleryPermissions.requested())
        first.model.onResume()
        second.model.onResume()
        first.model.connect()
        second.model.connect()
        first.model.onPause()
        assertFalse(first.model.permission.value.canShowPreviews)
        assertTrue(second.model.permission.value.canShowPreviews)
        first.destroy()
        first.job.join()
        assertTrue(second.job.isActive)
        right.connections.state.first { it.connectedSources == 1 }
        right.controller.selectDensity(4)
        right.controller.state.first { it.selectedColumns == 4 }
    }

    @Test
    fun `reopening while the last activity is still cancelling uses the same process owner`() = withProcess {
        val first = screen()
        val original = assertNotNull(first.model.runtime)
        val cancelling = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        first.model.viewModelScope.launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                withContext(NonCancellable) {
                    cancelling.complete(Unit)
                    release.await()
                }
            }
        }
        try {
            first.destroy()
            cancelling.await()
            assertFalse(first.job.isCompleted)
            val replacement = screen()
            val current = assertNotNull(replacement.model.runtime)
            assertSame(original.imageLoader, current.imageLoader)
            assertSame(original.connections, current.connections)
            assertNotSame(original.controller, current.controller)
            release.complete(Unit)
            first.job.join()
            assertTrue(replacement.job.isActive)
            current.controller.state.first { !it.loading }.also { assertNull(it.error) }
            assertEquals(1, opens)
        } finally {
            release.complete(Unit)
        }
    }

    @Test
    fun `failed initialization is not published and the next activity can retry`() = withProcess {
        failNextOpen = true
        val failed = screen()
        assertNull(failed.model.runtime)
        val retry = assertNotNull(screen().model.runtime)
        failed.destroy()
        assertSame(retry.connections, assertNotNull(screen().model.runtime).connections)
        assertEquals(2, opens)
    }

    @Test
    fun `retry in a new activity recovers a failed first gallery registration`() = withProcess {
        shadowOf(application).grantPermissions(*GalleryPermissions.requested())
        val first = screen()
        val state = assertNotNull(first.model.runtime).connections.state
        preventSourceRegistration()
        first.model.connect()
        state.first { it.error != null }
        assertEquals(0, state.value.connectedSources)
        first.destroy()
        first.job.join()
        execute("DROP TRIGGER reject_source")
        val next = screen()
        next.model.requestRefresh()
        state.first { it.connectedSources == 1 }
        assertEquals(1, opens)
    }

    @Test
    fun `unfinished gallery connection survives a new process and waits for permission`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val permissions = shadowOf(app)
        val prefs = app.getSharedPreferences(AndroidLibraryConstants.PERMISSIONS_PREFERENCES, Context.MODE_PRIVATE)
        val pending = AndroidLibraryConstants.CONNECT_GALLERY_PENDING
        permissions.grantPermissions(*GalleryPermissions.requested())
        val first = Fixture()
        try {
            val model = first.screen().model
            // The refresh worker may already be running. Never let it finish the INSERT before process loss.
            first.preventSourceRegistration()
            val flow = GalleryFirstRun(prefs, model::onPermissionResult)
            flow.refresh(true, null, false)
            assertNull(flow.step)
            assertTrue(prefs.getBoolean(pending, false))
        } finally {
            // Discard the first database and its trigger, retaining the pending preference.
            first.close()
        }
        permissions.denyPermissions(*GalleryPermissions.requested())
        withProcess {
            val restored = screen().model
            assertNull(GalleryFirstRun(prefs, restored::onPermissionResult).step)
            val state = assertNotNull(restored.runtime).connections.state
            restored.onResume()
            // Give the worker time to consume the pending request while access is still denied.
            val unexpected = withTimeoutOrNull(AndroidLibraryConstants.REFRESH_DEBOUNCE_MILLIS * 3) {
                state.first { it.connectedSources > 0 }
            }
            assertNull(unexpected)
            assertTrue(prefs.getBoolean(pending, false))
            permissions.grantPermissions(*GalleryPermissions.requested())
            restored.onResume()
            state.first { it.connectedSources == 1 }
            while (prefs.contains(pending)) kotlinx.coroutines.delay(10)
            assertEquals(1, opens)
        }
    }

    private fun withProcess(test: suspend Fixture.() -> Unit) = runBlocking {
        val fixture = Fixture()
        try {
            withTimeout(20_000) { fixture.test() }
        } finally {
            withTimeout(20_000) { fixture.close() }
        }
    }

    private class Fixture {
        val application: Application = RuntimeEnvironment.getApplication()
        private val screens = mutableListOf<Screen>()
        var failNextOpen = false
        var opens = 0
        private lateinit var database: PixroostDatabase
        private val storage = AndroidLibraryStorage.forProcess(application) {
            opens++
            if (failNextOpen) {
                failNextOpen = false
                error("Database unavailable")
            }
            pixroostDatabaseBuilder(application).applyPixroostDefaults(DefaultDispatcherProvider)
                .setDriver(AndroidSQLiteDriver()).build().also { database = it }
        }

        suspend fun preventSourceRegistration() = execute(
            "CREATE TRIGGER reject_source BEFORE INSERT ON source " +
                "BEGIN SELECT RAISE(ABORT, 'registration failed'); END",
        )

        suspend fun execute(sql: String) {
            database.useWriterConnection { writer -> writer.usePrepared(sql) { it.step() } }
        }

        fun screen() = Screen(application, storage).also { screens.add(it) }

        suspend fun close() {
            screens.forEach { it.destroy() }
            screens.forEach { it.job.join() }
            if (storage.isInitialized()) storage.value.close()
            application.deleteDatabase(DatabaseConstants.FILE_NAME)
        }
    }

    private class Screen(application: Application, storage: Lazy<AndroidLibraryStorage>) {
        private val activity = Robolectric.buildActivity(ComponentActivity::class.java).create()
        val model by activity.get().viewModels<AndroidLibraryViewModel> {
            viewModelFactory { initializer { AndroidLibraryViewModel(application, storage) } }
        }
        val job = model.viewModelScope.coroutineContext.job

        fun destroy() {
            if (job.isActive) activity.destroy()
        }
    }
}
