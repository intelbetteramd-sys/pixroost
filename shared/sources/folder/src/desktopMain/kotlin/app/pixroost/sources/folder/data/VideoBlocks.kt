package app.pixroost.sources.folder.data

import kotlinx.coroutines.ensureActive
import java.nio.ByteBuffer
import java.nio.file.NoSuchFileException
import java.security.MessageDigest
import kotlin.coroutines.CoroutineContext

/** One direct working block, a packed hash table, and no persistent snapshot. Access is serialized by the owner. */
internal class VideoBlocks(private val handle: VideoHandle, private val context: CoroutineContext) {
    private val digest = MessageDigest.getInstance(NioFolderConstants.HASH_ALGORITHM)
    private val block = ByteBuffer.allocateDirect(VideoBlockConstants.BYTES)
    private val hashes: ByteArray

    init {
        if (handle.size !in 1..VideoBlockConstants.MAX_BYTES) throw UnsupportedOperationException()
        val count = (handle.size - 1) / block.capacity() + 1
        hashes = ByteArray(count.toInt() * VideoBlockConstants.DIGEST_BYTES)
    }

    fun index(verify: () -> Unit): String {
        val whole = MessageDigest.getInstance(NioFolderConstants.HASH_ALGORITHM)
        var start = 0L
        while (start < handle.size) {
            verify()
            fill(start)
            whole.update(block.duplicate())
            digest.update(block)
            digest.digest(hashes, hashOffset(start), VideoBlockConstants.DIGEST_BYTES)
            start += block.limit()
        }
        return whole.digest().toHexString()
    }

    fun verified(offset: Long): ByteBuffer {
        val within = (offset % block.capacity()).toInt()
        val start = offset - within
        fill(start)
        digest.update(block.duplicate())
        val expected = hashOffset(start)
        val actual = digest.digest()
        if (actual.indices.any { actual[it] != hashes[expected + it] }) throw NoSuchFileException(null)
        return block.position(within)
    }

    private fun hashOffset(start: Long) = (start / block.capacity()).toInt() * VideoBlockConstants.DIGEST_BYTES

    private fun fill(start: Long) {
        block.clear()
        block.limit(minOf(handle.size - start, block.capacity().toLong()).toInt())
        while (block.hasRemaining()) {
            context.ensureActive()
            if (handle.read(start + block.position(), block) <= 0) throw NoSuchFileException(null)
        }
        block.flip()
    }
}
