package app.pixroost.sources.gallery.data

import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import app.pixroost.sources.gallery.data.model.GallerySnapshot
import app.pixroost.sources.gallery.data.model.GalleryVolume
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal class GalleryScanner(private val id: Long, private val gateway: MediaStoreGateway) {
    data class IndexedItem(val ref: RemoteRef, val legacyMetadata: SourceMedia?)

    class Checkpoint(val snapshot: GallerySnapshot, val itemsByVolume: Map<String, Map<String, IndexedItem>>)

    class Scan(val batch: ChangeBatch, val checkpoint: Checkpoint?, val volumeNames: Set<String>)

    private class VolumeScan(val upserts: List<SourceMedia>, val items: Map<String, IndexedItem>)

    @OptIn(ExperimentalUuidApi::class)
    suspend fun scan(previous: Checkpoint?, knownVolumes: Set<String>): Scan {
        val before = snapshot()
        if (previous != null) validateCursor(previous.snapshot, before)
        if (!before.access.canRead) throw GalleryAccessException()

        val upserts = mutableListOf<SourceMedia>()
        val removed = mutableListOf<RemoteRef>()
        val itemsByVolume = mutableMapOf<String, Map<String, IndexedItem>>()
        val previousVolumes = previous?.snapshot?.volumes.orEmpty().associateBy { it.name }
        for (volume in before.volumes) {
            currentCoroutineContext().ensureActive()
            val oldItems = previous?.itemsByVolume?.getValue(volume.name).orEmpty()
            val volumeScan = readVolume(volume, previousVolumes[volume.name]?.generation, oldItems)
            upserts.addAll(volumeScan.upserts)
            for ((key, oldItem) in oldItems) {
                if (key !in volumeScan.items) removed.add(oldItem.ref)
            }
            itemsByVolume[volume.name] = volumeScan.items
        }

        verifyLegacyInventory(before, itemsByVolume)
        check(snapshot() == before) { "Gallery changed during scan" }
        currentCoroutineContext().ensureActive()

        val volumeNames = before.volumes.map { it.name }.toSet()
        val fullAccess =
            before.access.isFull && before.unavailableVolumes.isEmpty() && volumeNames.containsAll(knownVolumes)
        val batch = ChangeBatch(
            sourceId = id,
            mode = if (previous == null) SyncMode.FULL else SyncMode.DELTA,
            upserts = upserts,
            removed = if (fullAccess) removed else emptyList(),
            nextCursor = if (fullAccess) SyncCursor(id, Uuid.random().toString()) else null,
            isComplete = true,
            coverage = if (fullAccess) InventoryCoverage.COMPLETE else InventoryCoverage.ACCESSIBLE_ONLY,
        )
        return Scan(
            batch,
            if (fullAccess) Checkpoint(before, itemsByVolume) else null,
            volumeNames + before.unavailableVolumes,
        )
    }

    private suspend fun readVolume(
        volume: GalleryVolume,
        sinceGeneration: Long?,
        oldItems: Map<String, IndexedItem>,
    ): VolumeScan {
        val rows = gateway.read(volume, sinceGeneration)
        val readItems = indexRows(volume, rows)

        if (sinceGeneration == null) {
            return VolumeScan(rows.filter { oldItems[it.ref.key]?.legacyMetadata != it }, readItems)
        }

        val keys = gateway.readKeys(volume)
        check(keys.containsAll(readItems.keys)) { "Gallery metadata and keys disagree" }
        val latestItems = keys.associateWith { key ->
            checkNotNull(readItems[key] ?: oldItems[key]) { "Gallery key is missing metadata" }
        }
        return VolumeScan(rows, latestItems)
    }

    private fun indexRows(volume: GalleryVolume, rows: List<SourceMedia>): Map<String, IndexedItem> {
        val items = rows.associate { item ->
            check(item.ref.sourceId == id) { "Gallery item belongs to another source" }
            item.ref.key to IndexedItem(item.ref, item.takeIf { volume.generation == null })
        }
        check(items.size == rows.size) { "Gallery returned duplicate keys" }
        return items
    }

    private suspend fun verifyLegacyInventory(
        before: GallerySnapshot,
        itemsByVolume: Map<String, Map<String, IndexedItem>>,
    ) {
        // Legacy versions stay the same for ordinary row changes. Re-read to catch an unstable inventory.
        for (volume in before.volumes.filter { it.generation == null }) {
            currentCoroutineContext().ensureActive()
            val current = indexRows(volume, gateway.read(volume))
            check(current == itemsByVolume.getValue(volume.name)) { "Legacy gallery changed during scan" }
        }
    }

    private suspend fun snapshot(): GallerySnapshot {
        val snapshot = gateway.snapshot()
        val volumes = snapshot.volumes.sortedBy { it.name }
        check(volumes.distinctBy { it.name }.size == volumes.size) { "Gallery returned duplicate volumes" }
        check(volumes.all { it.generation == null || it.generation >= 0 }) { "Gallery returned a negative generation" }
        return snapshot.copy(volumes = volumes, unavailableVolumes = snapshot.unavailableVolumes.toSet())
    }

    private fun validateCursor(previous: GallerySnapshot, current: GallerySnapshot) {
        if (previous.access != current.access || previous.volumes.size != current.volumes.size ||
            previous.unavailableVolumes != current.unavailableVolumes
        ) {
            throw InvalidGalleryCursorException()
        }
        for ((old, now) in previous.volumes.zip(current.volumes)) {
            val oldGeneration = old.generation
            val nowGeneration = now.generation
            val compatibleGeneration = if (oldGeneration == null) {
                nowGeneration == null
            } else {
                nowGeneration != null && nowGeneration >= oldGeneration
            }
            if (old.name != now.name || old.version != now.version || !compatibleGeneration) {
                throw InvalidGalleryCursorException()
            }
        }
    }
}
