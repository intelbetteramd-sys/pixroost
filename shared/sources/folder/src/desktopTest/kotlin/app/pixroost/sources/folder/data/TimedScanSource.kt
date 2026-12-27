package app.pixroost.sources.folder.data

import app.pixroost.core.result.AppResult
import app.pixroost.sources.api.domain.MediaSource
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.time.TimeSource
import kotlin.time.measureTime

internal class TimedScanSource(private val source: MediaSource) : MediaSource by source {
    var stats = ScanPageStats(SyncMode.FULL)
        private set
    var collectNs = 0L
        private set
    var maxPageNs = 0L
        private set
    var writeNs = 0L
        private set

    override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> = flow {
        val start = TimeSource.Monotonic.markNow()
        stats = ScanPageStats(if (cursor == null) SyncMode.FULL else SyncMode.DELTA)
        writeNs = 0
        maxPageNs = 0
        source.changes(cursor).collect { result ->
            stats.record(result)
            // The repository collects synchronously. Final reconciliation happens after the flow ends.
            val elapsed = measureTime { emit(result) }.inWholeNanoseconds
            maxPageNs = maxOf(maxPageNs, elapsed)
            writeNs += elapsed
        }
        collectNs = start.elapsedNow().inWholeNanoseconds
    }
}
