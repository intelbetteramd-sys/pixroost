package app.pixroost.sources.folder.data

import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.io.Buffer
import kotlinx.io.RawSource
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import java.nio.file.NoSuchFileException
import java.security.MessageDigest

/** The channel stays pinned while the caller reads and verifies the delivered bytes through EOF. */
internal class NioFolderOriginalStream(
    private val channel: SeekableByteChannel,
    val ref: RemoteRef,
    size: Long,
    private val expectedHash: String,
    private val verify: () -> Unit,
) : RawSource {
    private val bytes = ByteArray(NioFolderConstants.HASH_BUFFER_BYTES)
    private val buffer = ByteBuffer.wrap(bytes)
    private val digest = MessageDigest.getInstance(NioFolderConstants.HASH_ALGORITHM)
    private var remaining = size
    private var verifiedEnd = false

    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        require(byteCount >= 0) { "Byte count must be nonnegative" }
        check(channel.isOpen) { "Original stream is closed" }
        var succeeded = false
        try {
            verify()
            val count = when {
                byteCount == 0L -> 0L
                remaining == 0L -> verifyEnd()
                else -> readChunk(sink, byteCount)
            }
            succeeded = true
            return count
        } catch (error: IOException) {
            throw FolderErrors.streamFailure(error)
        } catch (error: SecurityException) {
            throw FolderErrors.streamFailure(error)
        } finally {
            if (!succeeded) {
                try {
                    close()
                } catch (_: IOException) {
                    // Preserve the read failure or cancellation.
                }
            }
        }
    }

    private fun readChunk(sink: Buffer, byteCount: Long): Long {
        buffer.clear()
        buffer.limit(minOf(byteCount, remaining, bytes.size.toLong()).toInt())
        val count = channel.read(buffer)
        if (count <= 0) throw NoSuchFileException(null)
        verify()
        digest.update(bytes, 0, count)
        sink.write(bytes, startIndex = 0, endIndex = count)
        remaining -= count
        return count.toLong()
    }

    private fun verifyEnd(): Long {
        // The size was rechecked above. Observing EOF needs no read past the caller's byte limit.
        if (!verifiedEnd && digest.digest().toHexString() != expectedHash) throw NoSuchFileException(null)
        verifiedEnd = true
        return -1L
    }

    override fun close() = channel.close()
}
