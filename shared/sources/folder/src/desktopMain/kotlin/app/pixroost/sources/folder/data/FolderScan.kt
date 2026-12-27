package app.pixroost.sources.folder.data

import app.pixroost.sources.api.data.ScanPages
import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.api.domain.model.SyncMode

internal class FolderScan(id: Long, previous: FolderSnapshot?, current: FolderSnapshot) {
    val rootIdentity = current.rootIdentity
    val checkpoint: FolderSnapshot?
    val pages: ScanPages

    init {
        if (previous != null && previous.rootIdentity != rootIdentity) throw InvalidFolderCursorException()
        val complete = rootIdentity != null && current.coverage == InventoryCoverage.COMPLETE
        val base = previous.takeIf { complete }
        val items = ArrayList<SourceMedia>(current.items.size)
        val changes = mutableListOf<SourceMedia>()
        // A null value marks a visited key. One table handles duplicate detection, reuse and removals.
        val index = HashMap<String, SourceMedia?>(maxOf(current.items.size, base?.items?.size ?: 0))
        base?.items?.forEach { index[it.ref.key] = it }
        for (item in current.items) {
            check(item.ref.sourceId == id) { "Folder items belong to another source" }
            val key = item.ref.key
            val old = index[key]
            check(old != null || !index.containsKey(key)) { "A folder inventory contains duplicate keys" }
            index[key] = null
            if (old != null && old == item) {
                items.add(old)
            } else {
                items.add(item)
                if (base != null) changes.add(item)
            }
        }
        val removed = mutableListOf<RemoteRef>()
        base?.items?.forEach { if (index[it.ref.key] != null) removed.add(it.ref) }
        checkpoint = if (complete) current.copy(items = items) else null
        pages = ScanPages(
            sourceId = id,
            mode = if (base == null) SyncMode.FULL else SyncMode.DELTA,
            upserts = if (base == null) items else changes,
            removed = removed,
            coverage = if (complete) InventoryCoverage.COMPLETE else InventoryCoverage.ACCESSIBLE_ONLY,
        )
    }
}
