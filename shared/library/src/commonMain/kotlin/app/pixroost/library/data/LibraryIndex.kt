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

    suspend fun applyFullPage(source: MediaSource, page: ChangeBatch, seenAt: Long, clearCursor: Boolean) =
        write(source) {
            if (clearCursor) sources.clearSyncCursor(source.id)
            applyPage(page, seenAt, applyRemovals = false)
        }

    suspend fun finishFull(source: MediaSource, seenKeys: Set<String>?, cursor: SyncCursor?, syncedAt: Long) =
        write(source) {
            if (seenKeys != null) reconcileFull(source.id, seenKeys)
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

    private suspend fun applyPage(page: ChangeBatch, seenAt: Long, applyRemovals: Boolean) {
        val affectedAssets = mutableSetOf<Long>()
        for (media in page.upserts) upserts.apply(media, seenAt, affectedAssets)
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

    private suspend fun reconcileFull(sourceId: Long, seenKeys: Set<String>) {
        var afterId = 0L
        while (true) {
            val rows = instanceIndex.getPresentBySource(sourceId, afterId, LibraryConstants.WRITE_BATCH_SIZE)
            if (rows.isEmpty()) break
            val missing = rows.filter { it.remoteKey !in seenKeys }
            if (missing.isNotEmpty()) {
                instanceIndex.markMissing(missing.map { it.id })
                refreshBest(missing.map { it.assetId }.toSet())
            }
            afterId = rows.last().id
        }
    }

    private suspend fun refreshBest(assetIds: Set<Long>) {
        for (ids in assetIds.chunked(LibraryConstants.WRITE_BATCH_SIZE)) {
            val best = instanceIndex.getBestPresentCopies(ids).associateBy { it.assetId }
            for (id in ids) assets.setBestInstance(id, best[id]?.id)
        }
    }
}
