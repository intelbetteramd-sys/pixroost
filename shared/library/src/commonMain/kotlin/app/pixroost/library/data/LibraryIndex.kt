package app.pixroost.library.data

import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.UnexpectedError
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.InstanceState
import app.pixroost.database.model.SourceStatus
import app.pixroost.library.domain.LibraryConstants
import app.pixroost.sources.api.domain.MediaSource
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SyncCursor
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class LibraryIndex(private val database: PixroostDatabase) {
    private val sources = database.sourceDao()
    private val assets = database.assetDao()
    private val instances = database.instanceDao()
    private val instanceIndex = database.instanceIndexDao()
    private val upserts = LibraryUpserts(assets, instances, instanceIndex)

    suspend fun readCursor(source: MediaSource): SyncCursor? =
        requireSource(source).syncCursor?.takeIf(String::isNotBlank)?.let { SyncCursor(source.id, it) }

    suspend fun clearCursor(source: MediaSource) = write(source) { sources.clearSyncCursor(source.id) }

    suspend fun applyFullPage(source: MediaSource, page: ChangeBatch, full: LibraryFullScan, clearCursor: Boolean) =
        write(source) {
            if (clearCursor) sources.clearSyncCursor(source.id)
            applyPage(page, full.seenAt, applyRemovals = false, full = full)
        }

    suspend fun finishFull(
        source: MediaSource,
        full: LibraryFullScan,
        cursor: SyncCursor?,
        syncedAt: Long,
        completeCoverage: Boolean,
    ) = write(source) {
        val affected = mutableSetOf<Long>()
        for (replacement in full.replacements) upserts.apply(replacement, full.seenAt, affected)
        refreshBest(affected)
        reconcileFull(source.id, full.seenKeys, completeCoverage)
        sources.finishSync(source.id, cursor?.value, syncedAt)
    }

    suspend fun finishDelta(
        source: MediaSource,
        pages: List<ChangeBatch>,
        cursor: SyncCursor?,
        seenAt: Long,
        syncedAt: Long,
        completeCoverage: Boolean,
    ) = write(source) {
        for (page in pages) applyPage(page, seenAt, applyRemovals = completeCoverage)
        sources.finishSync(source.id, cursor?.value, syncedAt)
    }

    private suspend fun write(source: MediaSource, block: suspend () -> Unit) {
        database.useWriterConnection { writer ->
            writer.immediateTransaction {
                requireSource(source)
                block()
                currentCoroutineContext().ensureActive()
            }
        }
    }

    private suspend fun requireSource(source: MediaSource): SourceEntity {
        val row = sources.getById(source.id) ?: throw SyncFailure(NotFoundError())
        val error = when {
            row.kind != LibraryMappings.sourceKind(source.kind) -> UnexpectedError()
            row.status == SourceStatus.DISABLED -> PermissionDeniedError()
            else -> null
        }
        if (error != null) throw SyncFailure(error)
        return row
    }

    private suspend fun applyPage(
        page: ChangeBatch,
        seenAt: Long,
        applyRemovals: Boolean,
        full: LibraryFullScan? = null,
    ) {
        val affectedAssets = mutableSetOf<Long>()
        for (chunk in page.upserts.chunked(LibraryConstants.WRITE_BATCH_SIZE)) {
            if (full != null && upserts.insertNew(chunk, seenAt, affectedAssets)) continue
            for (media in chunk) upserts.apply(media, seenAt, affectedAssets, full)
        }
        if (applyRemovals) {
            for (ref in page.removed) markRemoved(ref)?.let { affectedAssets.add(it) }
        }
        refreshBest(affectedAssets)
    }

    private suspend fun markRemoved(ref: RemoteRef): Long? {
        val copy = instances.findBySourceAndKey(ref.sourceId, ref.key)
        return if (copy?.state == InstanceState.PRESENT && (ref.revision == null || ref.revision == copy.revision)) {
            instanceIndex.markMissing(listOf(copy.id))
            copy.assetId
        } else {
            null
        }
    }

    private suspend fun reconcileFull(sourceId: Long, seenKeys: Set<String>, completeCoverage: Boolean) {
        var afterKey = ""
        while (true) {
            val rows = instanceIndex.getInventoryPage(sourceId, afterKey, LibraryConstants.WRITE_BATCH_SIZE)
            if (rows.isEmpty()) break
            val (seen, unseen) = rows.partition { it.remoteKey in seenKeys }
            val show = seen.filterNot { it.isAccessible }.map { it.id }
            val hide = unseen.filter { it.isAccessible }.map { it.id }
            if (show.isNotEmpty()) instanceIndex.setAccessibility(show, accessible = true)
            if (hide.isNotEmpty()) instanceIndex.setAccessibility(hide, accessible = false)
            if (completeCoverage) {
                val missing = unseen.filter { it.state == InstanceState.PRESENT }
                if (missing.isNotEmpty()) {
                    instanceIndex.markMissing(missing.map { it.id })
                    refreshBest(missing.map { it.assetId }.toSet())
                }
            }
            afterKey = rows.last().remoteKey
        }
    }

    private suspend fun refreshBest(assetIds: Set<Long>) {
        for (ids in assetIds.chunked(LibraryConstants.WRITE_BATCH_SIZE)) {
            assets.refreshBestInstances(ids)
        }
    }
}
