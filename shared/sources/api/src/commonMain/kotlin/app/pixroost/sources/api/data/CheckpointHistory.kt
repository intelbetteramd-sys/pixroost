package app.pixroost.sources.api.data

import app.pixroost.sources.api.domain.model.SyncCursor
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** FIFO per source. The caller serializes access with the corresponding root or volume state. */
class CheckpointHistory<T : Any>(private val sourceId: Long) {
    private class Entry<T>(val snapshot: T, val size: Int)

    private val entries = linkedMapOf<SyncCursor, Entry<T>>()
    private var retained = 0

    operator fun get(cursor: SyncCursor): T? = entries[cursor]?.snapshot

    /** An oversized inventory ends successfully without a cursor, so the next request starts from FULL. */
    @OptIn(ExperimentalUuidApi::class)
    fun remember(snapshot: T, size: Int): SyncCursor? {
        require(size >= 0)
        if (size > ScanConstants.MAX_ITEMS) {
            entries.clear()
            retained = 0
            return null
        }
        while (entries.size >= ScanConstants.MAX_CHECKPOINTS || retained + size > ScanConstants.MAX_ITEMS) {
            retained -= checkNotNull(entries.remove(entries.keys.first())).size
        }
        val cursor = SyncCursor(sourceId, Uuid.random().toString())
        entries[cursor] = Entry(snapshot, size)
        retained += size
        return cursor
    }
}
