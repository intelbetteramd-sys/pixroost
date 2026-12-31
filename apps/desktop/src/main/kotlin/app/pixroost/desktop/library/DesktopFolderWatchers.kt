package app.pixroost.desktop.library

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.appCatching
import app.pixroost.desktop.DesktopConstants
import app.pixroost.sources.folder.data.FolderMediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The refresh worker owns membership. Each subscription posts work only for its own folder. */
internal class DesktopFolderWatchers(
    private val scope: CoroutineScope,
    private val observe: (FolderMediaSource) -> Flow<AppResult<Unit>> = FolderMediaSource::invalidations,
    private val registrationTimeoutMillis: Long = DesktopConstants.WATCH_REGISTRATION_TIMEOUT_MILLIS,
    private val wakeWorker: () -> Unit,
) {
    private val watchers = mutableMapOf<Long, Subscription>()
    private val failed = MutableStateFlow(emptySet<Long>())
    val failedIds = failed.asStateFlow()

    suspend fun update(sources: List<FolderMediaSource>, restartStopped: Boolean, manual: Boolean = false): Set<Long> {
        val current = sources.associateBy { it.id }
        for (id in watchers.keys.toList()) {
            if (watchers.getValue(id).source !== current[id]) {
                watchers.remove(id)?.job?.cancelAndJoin()
                failed.update { it - id }
            }
        }
        val scans = mutableSetOf<Long>()
        for (source in sources) {
            val subscription = watchers.getOrPut(source.id) { Subscription(source) }
            if (subscription.prepare(restartStopped, manual)) scans.add(source.id)
        }
        return scans
    }

    /** A later folder may have received more signals while the worker was busy with earlier folders. */
    fun beginScan(id: Long) {
        watchers[id]?.consumePending()
    }

    private inner class Subscription(val source: FolderMediaSource) {
        var job: Job? = null
            private set
        private var status = Status.REGISTERING
        private var pending = false
        private var scanOnFailure = true

        @Synchronized
        fun consumePending() {
            pending = false
        }

        // Reserve one scan. Events after beginScan remain pending for the next turn.
        @Synchronized
        fun prepare(restartStopped: Boolean, manual: Boolean): Boolean {
            if (job == null || (restartStopped && status == Status.STOPPED)) {
                status = Status.REGISTERING
                job = scope.launch { watch() }
            }
            if (manual) {
                if (status == Status.REGISTERING) scanOnFailure = true else pending = true
            }
            return pending.also { pending = false }
        }

        private suspend fun CoroutineScope.watch() {
            // Keep the subscription alive after a slow registration so late readiness closes the gap.
            val deadline = launch {
                delay(registrationTimeoutMillis)
                registrationDelayed()
            }
            try {
                appCatching {
                    observe(source).takeWhile { it is AppResult.Success }.collect {
                        deadline.cancel()
                        signal()
                    }
                }
            } finally {
                deadline.cancelAndJoin()
            }
            currentCoroutineContext().ensureActive()
            unavailable(Status.STOPPED)
        }

        @Synchronized
        private fun signal() {
            if (status != Status.READY) {
                // First success starts the initial scan or reconciles a gap. Later successes are changes.
                status = Status.READY
                failed.update { it - source.id }
                scanOnFailure = true
            }
            requestScan()
        }

        @Synchronized
        private fun registrationDelayed() {
            if (status == Status.REGISTERING) unavailable(Status.DELAYED)
        }

        @Synchronized
        private fun unavailable(next: Status) {
            status = next
            failed.update { it + source.id }
            if (scanOnFailure) requestScan()
            scanOnFailure = false
        }

        private fun requestScan() {
            pending = true
            wakeWorker()
        }
    }

    private enum class Status {
        REGISTERING,
        READY,
        DELAYED,
        STOPPED,
    }
}
