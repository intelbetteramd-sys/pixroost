package app.pixroost.sources.api.data

import app.pixroost.core.result.AppResult
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.FlowCollector
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Takes ownership of validated lists. Only the current page is copied into a ChangeBatch. */
class ScanPages(
    private val sourceId: Long,
    private val mode: SyncMode,
    private val upserts: List<SourceMedia>,
    private val removed: List<RemoteRef>,
    private val coverage: InventoryCoverage,
) {
    val multiplePages: Boolean get() = upserts.size + removed.size > ScanConstants.PAGE_SIZE

    /** Intermediate tokens never enter history. Keep downstream exceptions outside source error mapping. */
    @OptIn(ExperimentalUuidApi::class)
    suspend fun emitTo(
        collector: FlowCollector<AppResult<ChangeBatch>>,
        finish: suspend () -> AppResult<SyncCursor?>,
    ) {
        var row = 0
        var removal = 0
        do {
            currentCoroutineContext().ensureActive()
            val count = minOf(ScanConstants.PAGE_SIZE, upserts.size - row)
            val deleted = minOf(ScanConstants.PAGE_SIZE - count, removed.size - removal)
            val last = row + count == upserts.size && removal + deleted == removed.size
            val cursor = if (last) finish() else AppResult.Success(SyncCursor(sourceId, Uuid.random().toString()))
            when (cursor) {
                is AppResult.Failure -> collector.emit(cursor)

                is AppResult.Success -> {
                    val page = ChangeBatch(
                        sourceId = sourceId,
                        mode = mode,
                        upserts = upserts.subList(row, row + count),
                        removed = removed.subList(removal, removal + deleted),
                        nextCursor = cursor.value,
                        isComplete = last,
                        coverage = coverage,
                    )
                    collector.emit(AppResult.Success(page))
                }
            }
            row += count
            removal += deleted
        } while (!last)
    }
}
