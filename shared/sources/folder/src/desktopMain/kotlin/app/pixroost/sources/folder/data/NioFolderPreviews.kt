package app.pixroost.sources.folder.data

import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.currentCoroutineContext
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path

/** Preview format limits and live fingerprint validation for one attached folder. */
internal class NioFolderPreviews(private val root: Path, private val content: NioFolderContent) {
    private val revisions = FolderPreviewRevisions()

    suspend fun invalidate() = revisions.invalidate()

    suspend fun validate(ref: RemoteRef, rootIdentity: String): RemoteRef {
        val path = content.resolve(ref)
        val boundary = NioFolderBoundary(root, currentCoroutineContext())
        val file = previewFile(path, boundary, rootIdentity)
        if (file.key != ref.key) throw NoSuchFileException(null)
        val lookup = revisions.find(file)
        val revision = lookup.revision
        return if (revision == null) {
            val verified = content.verify(ref.copy(revision = null), path, boundary, file)
            revisions.remember(file, checkNotNull(verified.revision), lookup)
            content.requireRevision(ref, checkNotNull(verified.revision))
        } else {
            // Opening proves live read access even when attributes remain readable after revocation.
            Files.newByteChannel(path, NioFolderConstants.READ_NOFOLLOW).use { channel ->
                if (channel.size() != file.size || boundary.file(path) != file) throw NoSuchFileException(null)
            }
            boundary.verifyRoot()
            content.requireRevision(ref, revision)
        }
    }

    suspend fun thumbnail(ref: RemoteRef, sizePx: Int, rootIdentity: String): ByteArray {
        val current = validate(ref, rootIdentity)
        val snapshot = content.openSnapshot(current, rootIdentity, FolderPreviewConstants.MAX_ORIGINAL_BYTES)
        val bytes = snapshot.use {
            val context = currentCoroutineContext()
            FolderPreviewInput(snapshot, context).use { input -> FolderPreviewDecoder.decode(input, sizePx, context) }
        }
        validate(current, rootIdentity)
        return bytes
    }

    private fun previewFile(path: Path, boundary: NioFolderBoundary, rootIdentity: String): NioFolderBoundary.File {
        if (boundary.rootIdentity != rootIdentity) throw NoSuchFileException(null)
        val file = boundary.file(path)
        val extension = path.fileName.toString().substringAfterLast('.', "").lowercase()
        if (extension !in FolderPreviewConstants.EXTENSIONS || file.size > FolderPreviewConstants.MAX_ORIGINAL_BYTES) {
            throw UnsupportedOperationException("File format or size exceeds the folder preview limits")
        }
        return file
    }
}
