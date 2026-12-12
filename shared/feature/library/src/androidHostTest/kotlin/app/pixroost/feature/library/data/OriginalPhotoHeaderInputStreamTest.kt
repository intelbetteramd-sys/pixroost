package app.pixroost.feature.library.data

import java.io.BufferedInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OriginalPhotoHeaderInputStreamTest {
    @Test
    fun `mark reset replays buffered bytes while new raw reads stop at the header cap`() {
        val limit = OriginalPhotoConstants.MAX_ANDROID_HEADER_BYTES
        val source = OriginalPhotoHeaderTestSource(ByteArray(limit + 1))
        val stream = BufferedInputStream(AndroidPhotoHeaderInputStream(source))
        stream.mark(limit)
        val bytes = ByteArray(64)
        assertEquals(bytes.size, stream.read(bytes))
        val fetchedBeforeReset = source.fetchedBytes
        stream.reset()
        assertEquals(bytes.size, stream.read(bytes))
        assertEquals(fetchedBeforeReset, source.fetchedBytes)

        assertFailsWith<UnsupportedOperationException> {
            while (stream.read(bytes) >= 0) {
                // Keep pulling through the exact header boundary.
            }
        }
        assertEquals(limit.toLong(), source.fetchedBytes)
    }

    @Test
    fun `skip is counted and zero length operations preserve the exhausted limit`() {
        val limit = OriginalPhotoConstants.MAX_ANDROID_HEADER_BYTES
        val source = OriginalPhotoHeaderTestSource(ByteArray(limit + 1))
        val stream = AndroidPhotoHeaderInputStream(source)

        assertEquals(limit.toLong(), stream.skip(limit.toLong()))
        assertEquals(limit.toLong(), source.fetchedBytes)
        assertEquals(0, stream.read(ByteArray(0)))
        assertEquals(0L, stream.skip(0))
        assertEquals(0L, stream.skip(-1))
        assertFailsWith<UnsupportedOperationException> { stream.read() }
        assertEquals(limit.toLong(), source.fetchedBytes)
    }

    @Test
    fun `finishing headers enables the remaining original bytes`() {
        val bytes = ByteArray(OriginalPhotoConstants.MAX_ANDROID_HEADER_BYTES + 1)
        val source = OriginalPhotoHeaderTestSource(bytes)
        val stream = AndroidPhotoHeaderInputStream(source)
        assertEquals(0, stream.read())

        stream.finishHeaders()
        assertEquals((bytes.size - 1).toLong(), stream.skip(bytes.size.toLong()))
        assertEquals(-1, stream.read())
        assertEquals(bytes.size.toLong(), source.fetchedBytes)
    }
}
