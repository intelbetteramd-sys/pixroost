package app.pixroost.sources.folder.data

import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.RawSource
import kotlinx.io.asSource
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import kotlin.coroutines.CoroutineContext
import kotlin.time.Instant

internal class NioFolderFiles(
    private val id: Long,
    private val root: Path,
    private val access: NioFolderAccess = NioFolderAccess(),
) : FolderFiles {
    private val content = NioFolderContent(id, root)
    private val originals = NioFolderOriginals(root, content)
    private val previews = NioFolderPreviews(root, content)

    override suspend fun rootIdentity(): String? = NioFolderBoundary(root, currentCoroutineContext()).rootIdentity

    init {
        require(id > 0) { "Source ID must be positive" }
        require(root.isAbsolute && root == root.normalize()) { "Folder root must be absolute and normalized" }
    }

    override suspend fun scan(verifyRoot: (String?) -> Unit): FolderSnapshot {
        val context = currentCoroutineContext()
        context.ensureActive()
        val boundary = NioFolderBoundary(root, context)
        verifyRoot(boundary.rootIdentity)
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
        previews.invalidate()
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
        access.entries(path).use { entries ->
            checkDirectory(boundary, path, directory)
            for (entry in entries) {
                val attributes = boundary.attributes(entry)
                when {
                    attributes.isSymbolicLink -> Unit

                    attributes.isOther -> limited = true

                    attributes.isDirectory -> pending.addLast(entry to boundary.directory(entry))

                    attributes.isRegularFile -> content.format(entry)?.let {
                        items.add(scanFile(entry, it, boundary, buffer))
                    }

                    else -> limited = true
                }
            }
        }
        return limited
    }

    override suspend fun open(ref: RemoteRef, expectedRoot: String?): RawSource =
        Channels.newInputStream(content.openSnapshot(ref, expectedRoot)).asSource()

    override suspend fun validateOriginal(ref: RemoteRef, maxBytes: Long, rootIdentity: String): RemoteRef =
        originals.validate(ref, maxBytes, rootIdentity)

    override suspend fun openOriginal(
        ref: RemoteRef,
        maxBytes: Long,
        rootIdentity: String,
        readerContext: CoroutineContext,
    ): RawSource = originals.open(ref, maxBytes, rootIdentity, readerContext)

    override suspend fun <T> withVideo(ref: RemoteRef, rootIdentity: String, use: suspend (FolderVideo) -> T): T =
        NioFolderVideos(root, content).withVideo(ref, rootIdentity, use)

    override suspend fun validatePreview(ref: RemoteRef, rootIdentity: String): RemoteRef =
        previews.validate(ref, rootIdentity)

    override suspend fun thumbnail(ref: RemoteRef, sizePx: Int, rootIdentity: String): ByteArray =
        previews.thumbnail(ref, sizePx, rootIdentity)

    private suspend fun scanFile(
        path: Path,
        format: NioFolderConstants.MediaFormat,
        boundary: NioFolderBoundary,
        buffer: ByteBuffer,
    ): SourceMedia {
        val file = boundary.file(path)
        val hash = access.open(path).use { channel ->
            content.hashVerified(channel, file, path, boundary, buffer)
        }
        val modifiedAt = file.modifiedAt.toInstant()
        return SourceMedia(
            ref = RemoteRef(id, file.key, content.revision(hash, file.fileId)),
            type = format.type,
            fileName = path.fileName.toString(),
            mimeType = format.mimeType,
            sizeBytes = file.size,
            modifiedAt = Instant.fromEpochSeconds(modifiedAt.epochSecond, modifiedAt.nano.toLong()),
            fileId = file.fileId,
            sha256 = hash,
        )
    }

    private fun checkDirectory(boundary: NioFolderBoundary, path: Path, expected: NioFolderBoundary.Directory) {
        if (boundary.directory(path) != expected) throw NoSuchFileException(null)
    }
}
