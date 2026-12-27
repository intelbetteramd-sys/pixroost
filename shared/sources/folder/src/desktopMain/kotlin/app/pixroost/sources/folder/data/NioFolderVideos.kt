package app.pixroost.sources.folder.data

import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.nio.file.FileSystems
import java.nio.file.NoSuchFileException
import java.nio.file.Path

internal class NioFolderVideos(private val root: Path, private val content: NioFolderContent) {
    suspend fun <T> withVideo(ref: RemoteRef, rootIdentity: String, use: suspend (FolderVideo) -> T): T {
        val path = content.resolve(ref)
        val fileId = ref.revision?.substringAfter(':', "")
        if (content.format(path)?.type != MediaType.VIDEO || fileId.isNullOrBlank()) throw NoSuchFileException(null)
        val context = currentCoroutineContext()
        context.ensureActive()
        val request = VideoPath(path, root.nameCount, rootIdentity, fileId, context)
        return open(request).use { handle ->
            request.pin(handle.identity)
            val verify = {
                context.ensureActive()
                // Request data access again. A descriptor opened before revocation may still be readable.
                open(request).use { verifyIdentity(handle.identity, it.identity) }
                context.ensureActive()
            }
            val blocks = VideoBlocks(handle, context)
            val video = VerifiedFolderVideo(handle, blocks, verify)
            withCancellation(video) {
                val hash = blocks.index(verify)
                content.requireRevision(ref, content.revision(hash, handle.identity.fileId))
                video.validate()
                use(video)
            }
        }
    }

    private fun verifyIdentity(expected: VideoIdentity, actual: VideoIdentity) {
        if (actual != expected) throw NoSuchFileException(null)
    }

    private fun open(request: VideoPath): VideoHandle {
        if (request.path.fileSystem != FileSystems.getDefault() ||
            System.getProperty("os.arch") !in setOf("amd64", "x86_64")
        ) {
            throw UnsupportedOperationException()
        }
        val os = System.getProperty("os.name")
        return when {
            os.startsWith("Windows", ignoreCase = true) -> WindowsVideoFiles.open(request)
            os == "Linux" -> LinuxVideoFiles.open(request)
            else -> throw UnsupportedOperationException()
        }
    }

    private suspend fun <T> withCancellation(video: FolderVideo, block: suspend () -> T) = coroutineScope {
        // Cancellation must reach a blocking native read even while the reading thread is busy.
        val guard = launch(start = CoroutineStart.UNDISPATCHED) {
            suspendCancellableCoroutine<Nothing> { waiting -> waiting.invokeOnCancellation { video.close() } }
        }
        try {
            block()
        } finally {
            guard.cancel()
            video.close()
        }
    }
}
