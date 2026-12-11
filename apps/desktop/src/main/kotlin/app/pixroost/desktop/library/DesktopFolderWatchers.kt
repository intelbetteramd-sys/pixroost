package app.pixroost.desktop.library

import app.pixroost.core.result.AppResult
import app.pixroost.sources.folder.data.FolderMediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

/** Keeps one watcher per folder in the desktop session's scope. */
internal class DesktopFolderWatchers(private val scope: CoroutineScope, private val requestRefresh: () -> Unit) {
    private val watchers = mutableMapOf<Long, Job>()

    suspend fun update(sources: List<FolderMediaSource>, restartStopped: Boolean) {
        val readyIds = sources.mapTo(mutableSetOf()) { it.id }
        for (id in watchers.keys.toList()) {
            if (id !in readyIds) watchers.remove(id)?.cancelAndJoin()
        }
        sources.forEach { source ->
            val existing = watchers[source.id]
            if (existing == null || (restartStopped && !existing.isActive)) startWatcher(source)
        }
    }

    private fun startWatcher(source: FolderMediaSource) {
        watchers[source.id] = scope.launch {
            var watched = false
            source.invalidations().collect { result ->
                if (result is AppResult.Success || watched) requestRefresh()
                if (result is AppResult.Success) watched = true
            }
        }
    }
}
