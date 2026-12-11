package app.pixroost.desktop.library

import app.pixroost.app.library.LibraryConnections
import app.pixroost.core.result.AppError
import app.pixroost.core.result.AppResult
import app.pixroost.sources.folder.data.FolderMediaSource

/** Scans only on explicit refresh, source changes or a gap in filesystem observation. */
internal class DesktopLibraryRefresh(
    private val connections: LibraryConnections,
    private val folders: DesktopFolderSources,
    private val watchers: DesktopFolderWatchers,
) {
    suspend fun run(scan: Boolean, restartStopped: Boolean) {
        var unavailable: AppError? = null
        if (scan) {
            connections.refresh(
                beforePage = { source -> folders.persistRoot(source as FolderMediaSource) },
                afterScan = { source -> folders.persistRoot(source as FolderMediaSource) },
            )
        } else {
            for (source in folders.readyToWatch()) {
                val result = source.checkAvailability()
                if (result is AppResult.Failure && unavailable == null) unavailable = result.error
            }
        }
        watchers.update(folders.readyToWatch(), restartStopped)
        unavailable?.let(connections::reportError)
    }
}
