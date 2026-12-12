package app.pixroost.feature.library.data

import kotlinx.io.Buffer
import kotlinx.io.RawSource

internal class OriginalPhotoHeaderTestSource(bytes: ByteArray) : RawSource {
    private val source = Buffer().apply { write(bytes) }
    var fetchedBytes = 0L
        private set

    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        val count = source.readAtMostTo(sink, byteCount)
        if (count > 0) fetchedBytes += count
        return count
    }

    override fun close() = Unit
}
