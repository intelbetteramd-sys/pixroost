package app.pixroost.desktop.video

import androidx.compose.ui.graphics.asSkiaBitmap
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class VideoBitmapTest {
    @Test
    fun `landscape frame preserves BGR channels and ignores RV32 alpha and padding`() {
        val source = ByteArray(64) { 42 }
        byteArrayOf(0, 0, -1, 0, 0, -1, 0, 1, -1, 0, 0, -128).copyInto(source)
        byteArrayOf(0x56, 0x34, 0x12, 17, -1, -1, -1, -1, 0, 0, 0, 0).copyInto(source, 32)
        val original = source.copyOf()

        val image = DesktopVideo.Frame(3, 2, 32, source).toVideoBitmap()

        assertContentEquals(original, source)
        assertEquals(3, image.width)
        assertEquals(2, image.height)
        val pixels = IntArray(6)
        image.readPixels(pixels)
        assertContentEquals(
            intArrayOf(
                0xFFFF0000.toInt(),
                0xFF00FF00.toInt(),
                0xFF0000FF.toInt(),
                0xFF123456.toInt(),
                0xFFFFFFFF.toInt(),
                0xFF000000.toInt(),
            ),
            pixels,
        )
    }

    @Test
    fun `portrait frame keeps its rows after the next frame reuses the source`() {
        val source = byteArrayOf(1, 0, 0, 0, 2, 0, 0, 0, 3, 0, 0, 0)
        val frame = DesktopVideo.Frame(1, 3, 4, source)
        val scratch = ByteArray(source.size)
        val first = frame.toVideoBitmap(scratch)
        source.fill(0)
        val second = frame.toVideoBitmap(scratch)

        assertEquals(1, first.width)
        assertEquals(3, first.height)
        assertTrue(first.asSkiaBitmap().isImmutable)
        val pixels = IntArray(3)
        second.readPixels(pixels)
        assertContentEquals(IntArray(3) { 0xFF000000.toInt() }, pixels)
        first.readPixels(pixels)
        assertContentEquals(intArrayOf(0xFF000001.toInt(), 0xFF000002.toInt(), 0xFF000003.toInt()), pixels)
    }

    @Test
    fun `invalid dimensions pitch and buffer lengths fail before allocation`() {
        // Multiplication by four wraps to a plausible four-byte size in Int arithmetic.
        val overflowingDimension = (1 shl 30) + 1
        val invalid = listOf(
            DesktopVideo.Frame(0, 1, 4, ByteArray(4)),
            DesktopVideo.Frame(-1, 1, 4, ByteArray(4)),
            DesktopVideo.Frame(1, 0, 4, ByteArray(0)),
            DesktopVideo.Frame(1, -1, 4, ByteArray(4)),
            DesktopVideo.Frame(2, 1, 4, ByteArray(4)),
            DesktopVideo.Frame(1, 1, -4, ByteArray(4)),
            DesktopVideo.Frame(1, 2, 32, ByteArray(63)),
            DesktopVideo.Frame(1, 2, 32, ByteArray(65)),
            DesktopVideo.Frame(overflowingDimension, 1, 4, ByteArray(4)),
            DesktopVideo.Frame(1, overflowingDimension, 4, ByteArray(4)),
        )
        for (frame in invalid) {
            assertFailsWith<IllegalArgumentException>(frame.toString()) { frame.toVideoBitmap() }
        }
    }
}
