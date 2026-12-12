package app.pixroost.feature.library.data

import kotlinx.coroutines.ensureActive
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSource
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException

/** Caps encoded data, including read-ahead and skips, with one additional byte reserved for EOF verification. */
internal class OriginalPhotoInput(private val stream: RawSource, private val context: CoroutineContext) : RawSource {
    private var remaining = OriginalPhotoConstants.MAX_ENCODED_BYTES
    private var reachedEnd = false
    private var readFailure: Exception? = null
    private val eofProbe = Buffer()

    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        checkRead()
        if (byteCount == 0L) return 0L
        return try {
            val count = when {
                reachedEnd -> -1L
                remaining == 0L -> probeEnd()
                else -> stream.readAtMostTo(sink, minOf(byteCount, remaining))
            }
            if (count > 0) remaining -= count
            if (count == -1L) reachedEnd = true
            context.ensureActive()
            count
        } catch (error: IOException) {
            recordFailure(error)
        } catch (error: SecurityException) {
            recordFailure(error)
        } catch (error: UnsupportedOperationException) {
            recordFailure(error)
        } catch (error: CancellationException) {
            recordFailure(error)
        }
    }

    private fun recordFailure(error: Exception): Nothing {
        readFailure = error
        throw error
    }

    private fun probeEnd(): Long {
        val count = stream.readAtMostTo(eofProbe, OriginalPhotoConstants.EOF_PROBE_BYTES)
        context.ensureActive()
        if (count >= 0) throw UnsupportedOperationException("Original exceeds the encoded read limit")
        return count
    }

    fun checkRead() {
        context.ensureActive()
        readFailure?.let { throw it }
    }

    fun verifyEnd() {
        val discard = Buffer()
        while (readAtMostTo(discard, OriginalPhotoConstants.DRAIN_CHUNK_BYTES) != -1L) discard.clear()
    }

    // The reader owns the source and closes it even if the decoder closes its adapter.
    override fun close() = Unit
}
