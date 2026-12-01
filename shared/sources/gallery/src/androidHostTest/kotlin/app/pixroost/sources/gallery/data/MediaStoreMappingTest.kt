package app.pixroost.sources.gallery.data

import android.database.MatrixCursor
import android.provider.MediaStore
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.gallery.data.model.GalleryVolume
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class MediaStoreMappingTest {
    @Test
    fun `identities distinguish volumes and types and reject paths authorities and noncanonical ids`() {
        val image = MediaStoreKey("external_primary", MediaType.PHOTO, 1)
        assertEquals(image, MediaStoreKey.parse(image.value))
        assertEquals("content://media/external_primary/images/media/1", image.uri().toString())
        assertNotEquals(image.value, MediaStoreKey("sdcard", MediaType.PHOTO, 1).value)
        assertNotEquals(image.value, MediaStoreKey("external_primary", MediaType.VIDEO, 1).value)
        listOf("content://evil/1", "../image/1", "external/image/-1", "external/image/01", "external/audio/1")
            .forEach { assertNull(MediaStoreKey.parse(it)) }
    }

    @Test
    fun `metadata preserves nulls uses seconds for modification and milliseconds for capture`() {
        val columns = MediaStoreColumns.projection(MediaType.PHOTO)
        MatrixCursor(columns).use { cursor ->
            cursor.addRow(
                columns.map { column ->
                    when (column) {
                        MediaStore.MediaColumns._ID -> 42L
                        MediaStore.MediaColumns.SIZE -> 1234L
                        MediaStore.MediaColumns.WIDTH -> 0
                        MediaStore.MediaColumns.HEIGHT -> null
                        MediaStore.MediaColumns.DATE_MODIFIED -> 20L
                        MediaStore.Images.Media.DATE_TAKEN -> 25_000L
                        MediaStore.MediaColumns.GENERATION_MODIFIED -> 7L
                        else -> null
                    }
                },
            )
            cursor.moveToFirst()
            val media = MediaStoreColumns.media(cursor, 1, GalleryVolume("sdcard", "v1", 7), MediaType.PHOTO)
            assertEquals("sdcard/image/42", media.ref.key)
            assertEquals(1234L, media.sizeBytes)
            assertEquals(Instant.fromEpochSeconds(20), media.modifiedAt)
            assertEquals(Instant.fromEpochSeconds(25), media.takenAt)
            assertNull(media.width)
            assertNull(media.height)
            assertNull(media.fileName)
            assertNull(media.durationMillis)
            assertNull(media.inSharedFolder)
            assertFalse(media.toString().contains("sdcard"))
        }
    }

    @Test
    @Config(sdk = [28])
    fun `legacy queries omit generation but include video duration`() {
        val columns = MediaStoreColumns.projection(MediaType.VIDEO).toList()
        assertFalse(MediaStore.MediaColumns.GENERATION_MODIFIED in columns)
        assertTrue(MediaStore.Video.Media.DURATION in columns)
    }
}
