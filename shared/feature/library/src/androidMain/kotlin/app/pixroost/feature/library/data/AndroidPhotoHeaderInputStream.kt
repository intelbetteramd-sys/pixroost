package app.pixroost.feature.library.data

import kotlinx.io.Buffer
import kotlinx.io.RawSource
import java.io.InputStream

/** Counts raw bytes before buffering so header replay cannot increase the preparatory read limit. */
internal class AndroidPhotoHeaderInputStream(private val source: RawSource) : InputStream() {
    private val transfer = Buffer()
    private val singleByte = ByteArray(1)
    private var remaining = OriginalPhotoConstants.MAX_ANDROID_HEADER_BYTES.toLong()
    private var headersFinished = false
    private var headerFailure: UnsupportedOperationException? = null

    override fun read(): Int {
        val count = read(singleByte, 0, singleByte.size)
        return if (count < 0) -1 else singleByte[0].toUByte().toInt()
    }

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
        if (offset < 0 || length < 0 || offset > bytes.size - length) {
            throw IndexOutOfBoundsException("Destination range is outside the buffer")
        }
        if (length == 0) return 0
        val count = source.readAtMostTo(transfer, readLimit(length))
        if (!headersFinished && count > 0) remaining -= count
        return if (count < 0) -1 else transfer.readAtMostTo(bytes, offset, offset + count.toInt())
    }

    private fun readLimit(length: Int): Long {
        checkHeaders()
        if (!headersFinished && remaining == 0L) {
            val failure = UnsupportedOperationException("Original image header exceeds the read limit")
            headerFailure = failure
            throw failure
        }
        return if (headersFinished) length.toLong() else minOf(length.toLong(), remaining)
    }

    fun checkHeaders() {
        headerFailure?.let { throw it }
    }

    fun finishHeaders() {
        checkHeaders()
        headersFinished = true
    }

    // OriginalPhotoReader owns the raw source, including EOF verification and closure.
    override fun close() = Unit
}
