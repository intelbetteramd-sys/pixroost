package app.pixroost.library.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.InvalidCursorError
import app.pixroost.core.result.UnexpectedError
import app.pixroost.core.result.appCatching
import app.pixroost.sources.api.domain.MediaSource
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

internal class LibrarySynchronizer(private val index: LibraryIndex, private val clock: Clock) {
    suspend fun synchronize(source: MediaSource): AppResult<Unit> = appCatching(::mapFailure) {
        val cursor = index.readCursor(source)
        try {
            collectCycle(source, cursor)
        } catch (failure: SyncFailure) {
            if (cursor == null || failure.error !is InvalidCursorError) throw failure
            index.clearCursor(source)
            collectCycle(source, cursor = null)
        }
    }

    private suspend fun collectCycle(source: MediaSource, cursor: SyncCursor?) {
        val seenAt = clock.now().toEpochMilliseconds()
        val seenKeys = mutableSetOf<String>()
        val deltas = mutableListOf<ChangeBatch>()
        var mode: SyncMode? = null
        var completeCoverage = true
        var finalPage: ChangeBatch? = null

        source.changes(cursor).collect { result ->
            currentCoroutineContext().ensureActive()
            check(finalPage == null) { "The source emitted a result after the final page" }
            val page = when (result) {
                is AppResult.Failure -> throw SyncFailure(result.error)
                is AppResult.Success -> result.value
            }
            validatePage(source.id, cursor, mode, page)
            completeCoverage = completeCoverage && page.coverage == InventoryCoverage.COMPLETE
            when (page.mode) {
                SyncMode.FULL -> {
                    index.applyFullPage(source, page, seenAt, clearCursor = mode == null && cursor != null)
                    page.upserts.mapTo(seenKeys) { it.ref.key }
                }

                SyncMode.DELTA -> deltas.add(page)
            }
            mode = page.mode
            if (page.isComplete) finalPage = page
        }

        currentCoroutineContext().ensureActive()
        val last = checkNotNull(finalPage) { "The source ended without a final page" }
        val checkpoint = last.nextCursor.takeIf { completeCoverage }
        val syncedAt = clock.now().toEpochMilliseconds()
        when (last.mode) {
            SyncMode.FULL -> index.finishFull(source, seenKeys.takeIf { completeCoverage }, checkpoint, syncedAt)
            SyncMode.DELTA -> index.finishDelta(source, deltas, checkpoint, seenAt, syncedAt, completeCoverage)
        }
    }

    private fun validatePage(sourceId: Long, cursor: SyncCursor?, mode: SyncMode?, page: ChangeBatch) {
        check(page.sourceId == sourceId) { "The page belongs to a different source" }
        check(mode == null || mode == page.mode) { "The source changed synchronization mode within one cycle" }
        check(cursor != null || page.mode == SyncMode.FULL) { "A scan without a checkpoint must start in FULL mode" }
        // ChangeBatch validates that every reference and checkpoint belongs to its immutable source ID.
    }

    private fun mapFailure(error: Exception) = when (error) {
        is CancellationException -> throw error
        is SyncFailure -> error.error
        else -> UnexpectedError(error)
    }
}
