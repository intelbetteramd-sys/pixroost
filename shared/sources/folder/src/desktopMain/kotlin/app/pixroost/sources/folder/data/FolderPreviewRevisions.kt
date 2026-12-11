package app.pixroost.sources.folder.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** SHA revisions previously verified against a live file fingerprint in this connection. */
internal class FolderPreviewRevisions {
    private val mutex = Mutex()
    private val entries = linkedMapOf<String, Entry>()
    private var scanEpoch = 0L

    suspend fun find(file: NioFolderBoundary.File): Lookup = mutex.withLock {
        val entry = entries.remove(file.key)?.takeIf { it.file == file }
        if (entry != null) entries[file.key] = entry
        Lookup(scanEpoch, entry?.revision)
    }

    suspend fun remember(file: NioFolderBoundary.File, revision: String, lookup: Lookup) {
        if (file.fileId == null) return
        mutex.withLock {
            if (lookup.scanEpoch == scanEpoch) {
                entries[file.key] = Entry(file, revision)
                if (entries.size > FolderPreviewConstants.MAX_VALIDATED_FILES) {
                    entries.remove(entries.keys.first())
                }
            }
        }
    }

    suspend fun invalidate() = mutex.withLock {
        scanEpoch++
        entries.clear()
    }

    data class Lookup(val scanEpoch: Long, val revision: String?)

    private data class Entry(val file: NioFolderBoundary.File, val revision: String)
}
