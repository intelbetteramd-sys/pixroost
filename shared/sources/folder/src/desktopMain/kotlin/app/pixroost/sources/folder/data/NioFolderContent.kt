package app.pixroost.sources.folder.data

import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.security.MessageDigest

/** Canonical reference resolution and verified private snapshots, shared by reads and preview generation. */
internal class NioFolderContent(private val id: Long, private val root: Path) {
    suspend fun openSnapshot(
        ref: RemoteRef,
        expectedRoot: String? = null,
        maxBytes: Long = Long.MAX_VALUE,
    ): SeekableByteChannel {
        val context = currentCoroutineContext()
        context.ensureActive()
        val path = resolve(ref)
        val boundary = NioFolderBoundary(root, context)
        if (expectedRoot != null && boundary.rootIdentity != expectedRoot) throw NoSuchFileException(null)
        val file = boundary.file(path)
        if (file.size > maxBytes) throw UnsupportedOperationException("Original exceeds the snapshot size limit")
        val snapshot = NioFolderSnapshots.create(root)
        var handedOff = false
        try {
            verify(ref, path, boundary, file, snapshot)
            snapshot.position(0)
            context.ensureActive()
            handedOff = true
            return snapshot
        } finally {
            if (!handedOff) {
                try {
                    snapshot.close()
                } catch (_: IOException) {
                    // Preserve the opening failure or cancellation.
                }
            }
        }
    }

    suspend fun verify(
        ref: RemoteRef,
        path: Path,
        boundary: NioFolderBoundary,
        file: NioFolderBoundary.File,
        snapshot: SeekableByteChannel? = null,
    ): RemoteRef {
        if (file.key != ref.key) throw NoSuchFileException(null)
        val buffer = ByteBuffer.allocate(NioFolderConstants.HASH_BUFFER_BYTES)
        val hash = Files.newByteChannel(path, NioFolderConstants.READ_NOFOLLOW).use { channel ->
            hashVerified(channel, file, path, boundary, buffer, snapshot)
        }
        boundary.verifyRoot()
        return requireRevision(ref, revision(hash, file.fileId))
    }

    fun requireRevision(ref: RemoteRef, actual: String): RemoteRef {
        if (ref.revision != null && ref.revision != actual) throw NoSuchFileException(null)
        return ref.copy(revision = actual)
    }

    suspend fun hashVerified(
        channel: SeekableByteChannel,
        file: NioFolderBoundary.File,
        path: Path,
        boundary: NioFolderBoundary,
        buffer: ByteBuffer,
        destination: SeekableByteChannel? = null,
    ): String {
        val context = currentCoroutineContext()
        verifyFile(channel, file, path, boundary)
        val digest = MessageDigest.getInstance(NioFolderConstants.HASH_ALGORITHM)
        while (true) {
            context.ensureActive()
            buffer.clear()
            if (channel.read(buffer) < 0) break
            if (channel.position() > file.size) throw NoSuchFileException(null)
            buffer.flip()
            digest.update(buffer.asReadOnlyBuffer())
            if (destination != null) {
                while (buffer.hasRemaining()) {
                    context.ensureActive()
                    destination.write(buffer)
                }
            }
        }
        if (channel.position() != file.size) throw NoSuchFileException(null)
        verifyFile(channel, file, path, boundary)
        return digest.digest().toHexString()
    }

    private fun verifyFile(
        channel: SeekableByteChannel,
        file: NioFolderBoundary.File,
        path: Path,
        boundary: NioFolderBoundary,
    ) {
        if (channel.size() != file.size || boundary.file(path) != file) throw NoSuchFileException(null)
    }

    fun resolve(ref: RemoteRef): Path {
        if (ref.sourceId != id) throw NoSuchFileException(null)
        val path = root.resolve(relativeKey(ref.key))
        if (format(path) == null) throw NoSuchFileException(null)
        return path
    }

    private fun relativeKey(key: String): Path {
        val relative = try {
            root.fileSystem.getPath(key)
        } catch (_: InvalidPathException) {
            throw NoSuchFileException(null)
        }
        val rooted = relative.root != null || relative.isAbsolute
        val traversal = relative.any { it.toString() == "." || it.toString() == ".." }
        if (rooted || traversal || relative.toString() != key) {
            throw NoSuchFileException(null)
        }
        return relative
    }

    fun format(path: Path): NioFolderConstants.MediaFormat? =
        NioFolderConstants.FORMATS[path.fileName.toString().substringAfterLast('.', "").lowercase()]

    fun revision(hash: String, fileId: String?): String = if (fileId == null) hash else "$hash:$fileId"
}
