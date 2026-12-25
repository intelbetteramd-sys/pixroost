package app.pixroost.android.library

import android.Manifest
import android.app.Application
import android.content.pm.ProviderInfo
import app.pixroost.core.result.AppResult
import app.pixroost.database.model.InstanceQuality
import app.pixroost.sources.api.domain.OriginalSource
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.gallery.data.AndroidMediaStoreGateway
import app.pixroost.sources.gallery.data.MediaStoreAccess
import app.pixroost.sources.gallery.data.MediaStoreGateway
import app.pixroost.sources.gallery.data.model.GallerySnapshot
import app.pixroost.sources.gallery.data.model.GalleryVolume
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AndroidGalleryOriginalTest {
    @Test
    fun `gallery cursor revision survives indexing and restart and rejects a later generation`() = runBlocking<Unit> {
        val app: Application = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)
        val provider = GalleryPhotoProvider()
        provider.attachInfo(app, ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", provider)

        AndroidGalleryReceiptFixture { id -> gateway(app, id) }.use { fixture ->
            val pinned = fixture.withSession {
                gallery.connect()
                refresh()
                assertNull(connections.state.value.error)
                verifyPhoto()
            }
            fixture.withSession {
                gallery.restore()
                assertEquals(pinned, verifyPhoto())
                val source = assertIs<OriginalSource>(connections.resolver.resolve(pinned.sourceId))
                provider.generation++
                assertIs<AppResult.Failure>(source.validateOriginal(pinned, 4096L))
            }
        }
    }

    private suspend fun AndroidGalleryReceiptFixture.Session.verifyPhoto(): RemoteRef {
        val page = connections.repository.getPage(10, timeZone = TimeZone.UTC)
        val item = page.groups.single().items.single()
        val candidate = assertNotNull(connections.repository.observeOriginal(item.assetId).first())
        val ref = candidate.ref
        assertEquals(item.bestCopy, ref)
        assertFalse(ref.revision.isNullOrBlank())
        val copy = assertNotNull(database.instanceDao().findBySourceAndKey(ref.sourceId, ref.key))
        assertEquals(InstanceQuality.UNKNOWN, copy.quality)
        assertEquals(copy.revision, ref.revision)
        val source = assertIs<OriginalSource>(connections.resolver.resolve(ref.sourceId))
        assertEquals(ref, assertIs<AppResult.Success<RemoteRef>>(source.validateOriginal(ref, 4096L)).value)
        return ref
    }

    private fun gateway(app: Application, id: Long): MediaStoreGateway {
        // Supply the volume normally discovered by the system. All rows go through the Android cursor mapper.
        val android = AndroidMediaStoreGateway(app, id)
        val volume = GalleryVolume("external_primary", "v1", 5L)
        return object : MediaStoreGateway by android {
            override suspend fun snapshot() = GallerySnapshot(MediaStoreAccess.current(app), listOf(volume))

            override suspend fun find(ref: RemoteRef) = android.read(volume).singleOrNull { it.ref.key == ref.key }
        }
    }
}
