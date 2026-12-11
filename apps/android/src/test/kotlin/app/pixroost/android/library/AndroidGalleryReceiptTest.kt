package app.pixroost.android.library

import android.app.Application
import app.pixroost.app.library.LibrarySourceConfigs
import app.pixroost.database.model.InstanceState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
class AndroidGalleryReceiptTest {
    @Test
    fun `a crash before afterScan persistence cannot forget an indexed SD card on Android 10`() = runBlocking {
        AndroidGalleryReceiptFixture().use { fixture ->
            val copyId = fixture.withSession {
                gallery.connect()
                assertFailsWith<CancellationException> {
                    refresh { throw CancellationException("Simulated process exit before afterScan persistence") }
                }
                val row = database.sourceDao().getAll().single()
                val receipt = LibrarySourceConfigs.decode(row.configJson)
                assertEquals(setOf("external_primary", "card"), receipt.knownVolumes)
                val copy = assertNotNull(
                    database.instanceDao().findBySourceAndKey(row.id, LegacyGalleryGateway.CARD_KEY),
                )
                assertEquals(InstanceState.PRESENT, copy.state)
                copy.id
            }
            fixture.gateway.cardMounted = false

            fixture.withSession {
                gallery.restore()
                refresh()

                val row = database.sourceDao().getAll().single()
                assertTrue("card" in LibrarySourceConfigs.decode(row.configJson).knownVolumes)
                val original = assertNotNull(database.instanceDao().getById(copyId))
                assertEquals(InstanceState.PRESENT, original.state)
                assertFalse(original.isAccessible)
                assertEquals(emptyList(), connections.repository.getPage(10, timeZone = TimeZone.UTC).groups)
            }
        }
    }
}
