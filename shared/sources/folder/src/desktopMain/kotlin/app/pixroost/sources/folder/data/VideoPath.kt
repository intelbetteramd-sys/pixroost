package app.pixroost.sources.folder.data

import kotlinx.coroutines.ensureActive
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import kotlin.coroutines.CoroutineContext

/** Reject a changed ancestor before opening its next child. No absolute metadata lookup after the walk. */
internal class VideoPath(
    val path: Path,
    private val rootDepth: Int,
    private val rootId: String,
    private val fileId: String,
    private val context: CoroutineContext,
) {
    private var ancestry: List<String>? = null

    fun pin(identity: VideoIdentity) {
        check(ancestry == null && identity.directories.size == path.nameCount)
        ancestry = identity.directories.toList()
    }

    fun checkDirectory(index: Int, id: String) {
        context.ensureActive()
        val expected = ancestry?.get(index)
        if (index == rootDepth && id != rootId) throw NoSuchFileException(null)
        if (expected != null && id != expected) throw NoSuchFileException(null)
    }

    fun checkFile(id: String) {
        context.ensureActive()
        if (fileId != id) throw NoSuchFileException(null)
    }
}
