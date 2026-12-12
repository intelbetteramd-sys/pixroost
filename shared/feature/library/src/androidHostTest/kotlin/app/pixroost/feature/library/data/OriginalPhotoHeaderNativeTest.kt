package app.pixroost.feature.library.data

import android.graphics.BitmapFactory
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.BufferedInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OriginalPhotoHeaderNativeTest {
    @Test
    fun `native JPEG bounds scanning cannot fetch beyond the header limit`() {
        val source = OriginalPhotoHeaderTestSource(longJpegHeader())
        val header = AndroidPhotoHeaderInputStream(source)
        val stream = BufferedInputStream(header)
        stream.mark(OriginalPhotoConstants.MAX_ANDROID_HEADER_BYTES)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }

        assertFailsWith<UnsupportedOperationException> {
            try {
                BitmapFactory.decodeStream(stream, null, bounds)
            } finally {
                header.checkHeaders()
            }
        }
        assertEquals(OriginalPhotoConstants.MAX_ANDROID_HEADER_BYTES.toLong(), source.fetchedBytes)
    }

    private fun longJpegHeader(): ByteArray {
        val data = Buffer()
        data.writeShort(0xffd8.toShort())
        val payload = ByteArray(65_533)
        repeat(66) {
            data.writeShort(0xffe2.toShort())
            data.writeShort(0xffff.toShort())
            data.write(payload)
        }
        data.writeShort(0xffd9.toShort())
        return data.readByteArray()
    }
}
