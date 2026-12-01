package app.pixroost.sources.gallery.data

import android.Manifest
import android.app.Application
import android.content.pm.ProviderInfo
import app.pixroost.sources.gallery.data.model.GalleryVolume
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
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class AndroidMediaStoreGatewayTest {
    @Test
    fun `an early end of a metadata or ID cursor fails instead of confirming missing rows`() = runTest {
        val (gateway, provider) = fixture()
        provider.rowCount = 2
        provider.truncateAfter = 1
        val volume = GalleryVolume("external_primary", "v1", 5)
        assertFailsWith<IOException> { gateway.read(volume) }
        assertFailsWith<IOException> { gateway.readKeys(volume) }
        assertTrue(provider.cursors.all { it.isClosed })
    }

    @Test
    fun `cancellation inside cursor traversal stops reading and closes both kinds of cursor`() = runTest {
        val (gateway, provider) = fixture()
        provider.rowCount = 10
        val volume = GalleryVolume("external_primary", "v1", 5)
        for (keysOnly in listOf(false, true)) {
            lateinit var reader: Job
            var returned = false
            provider.onMove = { position -> if (position == 0) reader.cancel() }
            reader = launch(start = CoroutineStart.LAZY) {
                if (keysOnly) gateway.readKeys(volume) else gateway.read(volume)
                returned = true
            }
            reader.start()
            reader.join()
            assertTrue(reader.isCancelled)
            assertFalse(returned)
            assertTrue(provider.cursors.last().isClosed)
        }
        assertEquals(2, provider.queries.size)
        assertEquals(listOf(0, 0), provider.positions)
    }

    @Test
    fun `generation scan filters metadata while ID comparison covers all rows and closes cursors`() = runTest {
        val (gateway, provider) = fixture()
        val volume = GalleryVolume("external_primary", "v1", 5)
        val rows = gateway.read(volume, sinceGeneration = 4)
        assertEquals(2, rows.size)
        assertTrue(provider.queries.all { it.first == "generation_modified > ?" && it.second == listOf("4") })

        val keys = gateway.readKeys(volume)
        assertEquals(setOf("external_primary/image/42", "external_primary/video/42"), keys)
        assertTrue(provider.queries.takeLast(2).all { it.first == null && it.second == null })
        assertTrue(provider.cursors.all { it.isClosed })
    }

    @Test
    fun `a null provider cursor is a failed scan rather than an empty inventory`() = runTest {
        val (gateway, provider) = fixture()
        provider.returnNull = true
        assertFailsWith<IOException> { gateway.read(GalleryVolume("external_primary", "v1", 5)) }
    }

    @Test
    fun `a provider security exception remains a permission failure`() = runTest {
        val (gateway, provider) = fixture()
        provider.denied = true
        assertFailsWith<GalleryAccessException> { gateway.readKeys(GalleryVolume("external_primary", "v1", 5)) }
    }

    private fun fixture(): Pair<AndroidMediaStoreGateway, RecordingMediaProvider> {
        val app: Application = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        val provider = RecordingMediaProvider()
        provider.attachInfo(app, ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", provider)
        return AndroidMediaStoreGateway(app, 1) to provider
    }
}
