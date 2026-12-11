package app.pixroost.sources.gallery.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.os.CancellationSignal
import android.os.OperationCanceledException
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryPreviewPngTest {
    @Test
    fun `a legacy JPEG orientation rotates the preview before scaling and encoding`() {
        val original = Bitmap.createBitmap(640, 320, Bitmap.Config.ARGB_8888)
        val signal = CancellationSignal()
        val oriented = LegacyPhotoOrientation.apply(original, ExifInterface.ORIENTATION_ROTATE_90, signal)
        assertTrue(original.isRecycled)
        val bytes = GalleryPreviewPng.encode(oriented, 64, signal)
        assertTrue(oriented.isRecycled)
        val preview = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        try {
            assertEquals(32, preview.width)
            assertEquals(64, preview.height)
        } finally {
            preview.recycle()
        }
    }

    @Test
    fun `encoding a cancelled request releases the acquired bitmap`() {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val signal = CancellationSignal().apply { cancel() }
        assertFailsWith<OperationCanceledException> { GalleryPreviewPng.encode(bitmap, 4, signal) }
        assertTrue(bitmap.isRecycled)
    }
}
