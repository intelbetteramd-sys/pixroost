package app.pixroost.sources.folder.data

import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.coroutines.CoroutineContext

/** Fresh revision checks and bounded reads of the live original for the viewer. */
internal class NioFolderOriginals(private val root: Path, private val content: NioFolderContent) {
    suspend fun validate(ref: RemoteRef, maxBytes: Long, rootIdentity: String): RemoteRef =
        open(ref, maxBytes, rootIdentity, currentCoroutineContext()).use { it.ref }

    fun open(ref: RemoteRef, maxBytes: Long, rootIdentity: String, context: CoroutineContext): NioFolderOriginalStream {
        context.ensureActive()
        require(maxBytes > 0) { "Original size limit must be positive" }
        val path = content.resolve(ref)
        val boundary = attachedBoundary(rootIdentity, context)
        val file = boundedFile(ref, path, boundary, maxBytes)
        val fileId = file.fileId ?: throw UnsupportedOperationException("Original requires a stable file identity")
        val channel = Files.newByteChannel(path, NioFolderConstants.READ_NOFOLLOW)
        var handedOff = false
        try {
            val verify = {
                boundary.verifyRoot()
                if (boundary.file(path) != file || channel.size() != file.size) throw NoSuchFileException(null)
                context.ensureActive()
            }
            verify()
            val hash = hash(channel, file.size, context)
            verify()
            val pinned = content.requireRevision(ref, content.revision(hash, fileId))
            channel.position(0)
            return NioFolderOriginalStream(channel, pinned, file.size, hash, verify).also { handedOff = true }
        } finally {
            if (!handedOff) {
                try {
                    channel.close()
                } catch (_: IOException) {
                    // Preserve the opening failure or cancellation.
                }
            }
        }
    }

    private fun attachedBoundary(rootIdentity: String, context: CoroutineContext): NioFolderBoundary {
        val boundary = NioFolderBoundary(root, context)
        if (boundary.rootIdentity != rootIdentity) throw NoSuchFileException(null)
        return boundary
    }

    private fun boundedFile(
        ref: RemoteRef,
        path: Path,
        boundary: NioFolderBoundary,
        maxBytes: Long,
    ): NioFolderBoundary.File {
        val file = boundary.file(path)
        if (file.key != ref.key) throw NoSuchFileException(null)
        if (file.size > maxBytes) throw UnsupportedOperationException("Original exceeds the viewer size limit")
        return file
    }

    private fun hash(channel: SeekableByteChannel, size: Long, context: CoroutineContext): String {
        val digest = MessageDigest.getInstance(NioFolderConstants.HASH_ALGORITHM)
        val buffer = ByteBuffer.allocate(NioFolderConstants.HASH_BUFFER_BYTES)
        var remaining = size
        while (remaining > 0) {
            context.ensureActive()
            buffer.clear()
            buffer.limit(minOf(buffer.capacity().toLong(), remaining).toInt())
            val count = channel.read(buffer)
            if (count <= 0) throw NoSuchFileException(null)
            remaining -= count
            buffer.flip()
            digest.update(buffer)
        }
        return digest.digest().toHexString()
    }
}
