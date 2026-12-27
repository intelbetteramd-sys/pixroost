package app.pixroost.sources.gallery.data

import app.pixroost.sources.api.data.CheckpointHistory
import app.pixroost.sources.api.domain.model.SyncCursor
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Volume receipts precede the first page. Only the final page can produce a reusable cursor. */
internal class GalleryCheckpoints(id: Long, knownVolumes: Set<String>) {
    private val mutex = Mutex()
    private val history = CheckpointHistory<GalleryScanner.Checkpoint>(id)
    private val volumes = knownVolumes.toMutableSet()

    suspend fun knownVolumes(): Set<String> = mutex.withLock { volumes.toSet() }

    suspend fun previous(cursor: SyncCursor) = mutex.withLock {
        history[cursor] ?: throw InvalidGalleryCursorException()
    }

    suspend fun begin(scan: GalleryScanner.Scan) {
        mutex.withLock {
            verify(scan)
            volumes.addAll(scan.volumeNames)
        }
    }

    suspend fun finish(scan: GalleryScanner.Scan): SyncCursor? = mutex.withLock {
        verify(scan)
        scan.checkpoint?.let { checkpoint ->
            history.remember(checkpoint, checkpoint.itemsByVolume.values.sumOf { it.size })
        }
    }

    private suspend fun verify(scan: GalleryScanner.Scan) {
        currentCoroutineContext().ensureActive()
        check(scan.checkpoint == null || scan.volumeNames.containsAll(volumes)) {
            "The scan does not cover all currently known volumes"
        }
    }
}
