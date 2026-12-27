package app.pixroost.sources.folder.data

import app.pixroost.core.result.AppResult
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.api.domain.model.SyncMode
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

internal class ScanPageStats(val mode: SyncMode) {
    var pages = 0
        private set
    var rows = 0
        private set
    var largest = 0
        private set
    private var finalCursor: SyncCursor? = null

    fun record(result: AppResult<ChangeBatch>) {
        check(finalCursor == null)
        val page = assertIs<AppResult.Success<ChangeBatch>>(result).value
        assertEquals(mode, page.mode)
        assertEquals(InventoryCoverage.COMPLETE, page.coverage)
        assertEquals(0, page.removed.size)
        pages++
        rows += page.upserts.size
        largest = maxOf(largest, page.upserts.size)
        if (page.isComplete) finalCursor = assertNotNull(page.nextCursor)
    }

    fun finish(expected: Int): SyncCursor {
        assertEquals(expected, rows)
        return assertNotNull(finalCursor)
    }
}
