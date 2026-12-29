package app.pixroost.desktop.video

import app.pixroost.app.library.LibraryConnections
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.sources.folder.data.FolderMediaSource
import app.pixroost.sources.folder.data.FolderVideo
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/** Keeps the Room selection and the pinned descriptor scoped to the same caller. */
internal class DesktopVideoSource(
    private val connections: LibraryConnections,
    private val create: (FolderVideo) -> DesktopVideo = DesktopVideo::open,
) {
    suspend fun <T> withVideo(assetId: Long, use: suspend (DesktopVideo) -> T): AppResult<T> =
        withOriginal(assetId) { session, _ -> use(session) }

    suspend fun <T> withOriginal(assetId: Long, use: suspend (DesktopVideo, String?) -> T): AppResult<T> {
        val candidates = connections.repository.observeFolderVideo(assetId)
        val original = candidates.first()
        val source = original?.let { connections.resolver.resolve(it.ref.sourceId) } as? FolderMediaSource
        if (source == null || original == null) return AppResult.Failure(NotFoundError())
        val valid = candidates.map {
            it == original && connections.resolver.resolve(original.ref.sourceId) === source
        }
        return VideoSelection.whileValid(valid) {
            source.withVideo(original.ref) { input ->
                create(input).use { session ->
                    coroutineScope {
                        val guard = launch(start = CoroutineStart.UNDISPATCHED) {
                            suspendCancellableCoroutine<Nothing> { wait ->
                                wait.invokeOnCancellation { session.close() }
                            }
                        }
                        try {
                            currentCoroutineContext().ensureActive()
                            use(session, original.fileName)
                        } finally {
                            guard.cancel()
                        }
                    }
                }
            }
        }
    }
}
