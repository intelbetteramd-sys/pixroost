package app.pixroost.sources.folder.data

import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.RawSource
import kotlinx.io.asSource
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.SeekableByteChannel
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.time.Instant

internal class NioFolderFiles(private val id: Long, private val root: Path) : FolderFiles {
    override suspend fun rootIdentity(): String? = NioFolderBoundary(root, currentCoroutineContext()).rootIdentity

    init {
        require(id > 0) { "Source ID must be positive" }
        require(root.isAbsolute && root == root.normalize()) { "Folder root must be absolute and normalized" }
    }

    override suspend fun scan(): FolderSnapshot {
        val context = currentCoroutineContext()
        context.ensureActive()
        val boundary = NioFolderBoundary(root, context)
        val pending = ArrayDeque<Pair<Path, NioFolderBoundary.Directory>>()
        pending.addLast(root to boundary.directory(root))
        val visited = mutableListOf<Pair<Path, NioFolderBoundary.Directory>>()
        val items = mutableListOf<SourceMedia>()
        var coverage = InventoryCoverage.COMPLETE
        val buffer = ByteBuffer.allocate(NioFolderConstants.HASH_BUFFER_BYTES)

        while (pending.isNotEmpty()) {
            val (path, directory) = pending.removeLast()
            checkDirectory(boundary, path, directory)
            if (scanDirectory(path, directory, boundary, pending, items, buffer)) {
                coverage = InventoryCoverage.ACCESSIBLE_ONLY
            }
            checkDirectory(boundary, path, directory)
            visited.add(path to directory)
        }
        val sorted = items.sortedBy { it.ref.key }
        for ((path, directory) in visited) {
            checkDirectory(boundary, path, directory)
        }
        boundary.verifyRoot()
        context.ensureActive()
        return FolderSnapshot(boundary.rootIdentity, sorted, coverage)
    }

    private suspend fun scanDirectory(
        path: Path,
        directory: NioFolderBoundary.Directory,
        boundary: NioFolderBoundary,
        pending: ArrayDeque<Pair<Path, NioFolderBoundary.Directory>>,
        items: MutableList<SourceMedia>,
        buffer: ByteBuffer,
    ): Boolean {
        var limited = false
        Files.newDirectoryStream(path).use { entries ->
            checkDirectory(boundary, path, directory)
            for (entry in entries) {
                val attributes = boundary.attributes(entry)
                when {
                    attributes.isSymbolicLink -> Unit

                    attributes.isOther -> limited = true

                    attributes.isDirectory -> pending.addLast(entry to boundary.directory(entry))

                    attributes.isRegularFile -> mediaFormat(entry)?.let {
                        items.add(scanFile(entry, it, boundary, buffer))
                    }

                    else -> limited = true
                }
            }
        }
        return limited
    }

    override suspend fun open(ref: RemoteRef): RawSource {
        val context = currentCoroutineContext()
        context.ensureActive()
        val path = resolve(ref)
        val boundary = NioFolderBoundary(root, context)
        val file = boundary.file(path)
        if (file.key != ref.key) throw NoSuchFileException(null)
        val snapshot = NioFolderSnapshots.create(root)
        var handedOff = false
        try {
            val buffer = ByteBuffer.allocate(NioFolderConstants.HASH_BUFFER_BYTES)
            val hash = Files.newByteChannel(path, NioFolderConstants.READ_NOFOLLOW).use { channel ->
                verifyAndHash(channel, file, path, boundary, buffer, snapshot)
            }
            boundary.verifyRoot()
            if (ref.revision != null && ref.revision != revision(hash, file.fileId)) {
                throw NoSuchFileException(null)
            }
            snapshot.position(0)
            val source = Channels.newInputStream(snapshot).asSource()
            context.ensureActive()
            handedOff = true
            return source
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

    private suspend fun scanFile(
        path: Path,
        format: NioFolderConstants.MediaFormat,
        boundary: NioFolderBoundary,
        buffer: ByteBuffer,
    ): SourceMedia {
        val file = boundary.file(path)
        val hash = Files.newByteChannel(path, NioFolderConstants.READ_NOFOLLOW).use { channel ->
            verifyAndHash(channel, file, path, boundary, buffer)
        }
        val modifiedAt = file.modifiedAt.toInstant()
        return SourceMedia(
            ref = RemoteRef(id, file.key, revision(hash, file.fileId)),
            type = format.type,
            fileName = path.fileName.toString(),
            mimeType = format.mimeType,
            sizeBytes = file.size,
            modifiedAt = Instant.fromEpochSeconds(modifiedAt.epochSecond, modifiedAt.nano.toLong()),
            fileId = file.fileId,
            sha256 = hash,
        )
    }

    private suspend fun verifyAndHash(
        channel: SeekableByteChannel,
        file: NioFolderBoundary.File,
        path: Path,
        boundary: NioFolderBoundary,
        buffer: ByteBuffer,
        destination: SeekableByteChannel? = null,
    ): String {
        val context = currentCoroutineContext()
        if (boundary.file(path) != file || channel.size() != file.size) throw NoSuchFileException(null)
        val digest = MessageDigest.getInstance(NioFolderConstants.HASH_ALGORITHM)
        while (true) {
            context.ensureActive()
            buffer.clear()
            if (channel.read(buffer) < 0) break
            buffer.flip()
            digest.update(buffer.asReadOnlyBuffer())
            if (destination != null) {
                while (buffer.hasRemaining()) {
                    context.ensureActive()
                    destination.write(buffer)
                }
            }
        }
        if (channel.position() != file.size || channel.size() != file.size || boundary.file(path) != file) {
            throw NoSuchFileException(null)
        }
        return digest.digest().toHexString()
    }

    private fun resolve(ref: RemoteRef): Path {
        if (ref.sourceId != id) throw NoSuchFileException(null)
        val path = root.resolve(relativeKey(ref.key))
        if (mediaFormat(path) == null) throw NoSuchFileException(null)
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

    private fun mediaFormat(path: Path): NioFolderConstants.MediaFormat? =
        NioFolderConstants.FORMATS[path.fileName.toString().substringAfterLast('.', "").lowercase()]

    private fun revision(hash: String, fileId: String?): String = if (fileId == null) hash else "$hash:$fileId"

    private fun checkDirectory(boundary: NioFolderBoundary, path: Path, expected: NioFolderBoundary.Directory) {
        if (boundary.directory(path) != expected) throw NoSuchFileException(null)
    }
}
