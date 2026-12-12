package app.pixroost.feature.library.data

import androidx.compose.ui.graphics.ImageBitmap
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.feature.library.data.OriginalPhotoTestFixtures.encoded
import app.pixroost.feature.library.data.OriginalPhotoTestFixtures.loader
import app.pixroost.feature.library.data.OriginalPhotoTestFixtures.original
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.io.RawSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame

class OriginalPhotoEncodedLimitTest {
    @Test
    fun `encoded cap includes bytes the decoder leaves unread and one EOF probe`() = runTest {
        val limit = OriginalPhotoConstants.MAX_ENCODED_BYTES
        val source = OriginalPhotoTestSource(encoded("png", 2, 2), trailingBytes = limit)
        val result = assertIs<AppResult.Failure>(loader(source).load(original(source)))

        assertIs<UnsupportedOperationError>(result.error)
        assertEquals(limit + OriginalPhotoConstants.EOF_PROBE_BYTES, source.readBytes)
        assertEquals(listOf("validate", "open", "close"), source.events)
    }

    @Test
    fun `original exactly at the encoded cap succeeds only after a one byte EOF request`() = runTest {
        val limit = OriginalPhotoConstants.MAX_ENCODED_BYTES
        val png = encoded("png", 2, 2)
        val source = OriginalPhotoTestSource(png, trailingBytes = limit - png.size)
        var probes = 0
        source.endOfInput = { requested ->
            assertEquals(OriginalPhotoConstants.EOF_PROBE_BYTES, requested)
            probes++
        }

        val bitmap = assertIs<AppResult.Success<ImageBitmap>>(loader(source).load(original(source))).value
        assertEquals(2, bitmap.width)
        assertEquals(2, bitmap.height)
        assertEquals(limit, source.readBytes)
        assertEquals(1, probes)
        assertEquals(listOf("validate", "open", "close", "validate"), source.events)
    }

    @Test
    fun `provider error thrown while checking EOF remains the recorded input failure`() = runTest {
        val source = OriginalPhotoTestSource(ByteArray(0), OriginalPhotoConstants.MAX_ENCODED_BYTES)
        val failure = IOException("EOF integrity verification failed")
        source.endOfInput = { requested ->
            assertEquals(OriginalPhotoConstants.EOF_PROBE_BYTES, requested)
            throw failure
        }
        val raw = assertIs<AppResult.Success<RawSource>>(
            source.openOriginal(source.pinned, OriginalPhotoConstants.MAX_ENCODED_BYTES),
        ).value

        raw.use {
            val input = OriginalPhotoInput(raw, currentCoroutineContext())
            assertSame(failure, assertFailsWith<IOException> { input.verifyEnd() })
            assertSame(failure, assertFailsWith<IOException> { input.checkRead() })
        }
        assertEquals(OriginalPhotoConstants.MAX_ENCODED_BYTES, source.readBytes)
        assertEquals(listOf("open", "close"), source.events)
    }

    @Test
    fun `cancellation triggered by the EOF probe propagates through the input checkpoint`() = runTest {
        val source = OriginalPhotoTestSource(ByteArray(0), OriginalPhotoConstants.MAX_ENCODED_BYTES)
        val readContext = Job()
        source.endOfInput = { requested ->
            assertEquals(OriginalPhotoConstants.EOF_PROBE_BYTES, requested)
            readContext.cancel()
        }
        val raw = assertIs<AppResult.Success<RawSource>>(
            source.openOriginal(source.pinned, OriginalPhotoConstants.MAX_ENCODED_BYTES),
        ).value

        try {
            raw.use {
                val input = OriginalPhotoInput(raw, readContext)
                assertFailsWith<CancellationException> { input.verifyEnd() }
                assertFailsWith<CancellationException> { input.checkRead() }
            }
        } finally {
            readContext.cancel()
        }
        assertEquals(OriginalPhotoConstants.MAX_ENCODED_BYTES, source.readBytes)
        assertEquals(listOf("open", "close"), source.events)
    }
}
