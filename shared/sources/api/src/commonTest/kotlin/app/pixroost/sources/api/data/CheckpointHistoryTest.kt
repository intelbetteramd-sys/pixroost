package app.pixroost.sources.api.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CheckpointHistoryTest {
    @Test
    fun `budget includes every snapshot even when values are shared`() {
        val history = CheckpointHistory<String>(1)
        val half = ScanConstants.MAX_ITEMS / 2
        val first = assertNotNull(history.remember("same", half))
        val second = assertNotNull(history.remember("same", half))
        assertEquals("same", history[first])
        history.remember("one", 1)
        assertNull(history[first])
        assertEquals("same", history[second])
        val full = assertNotNull(history.remember("full", ScanConstants.MAX_ITEMS))
        assertNull(history[second])
        assertEquals("full", history[full])
        assertNull(history.remember("large", ScanConstants.MAX_ITEMS + 1))
        assertNull(history[full])
        assertNotNull(history.remember("small", 1))
    }

    @Test
    fun `empty snapshots still obey the count limit`() {
        val history = CheckpointHistory<Int>(1)
        val first = assertNotNull(history.remember(0, 0))
        repeat(ScanConstants.MAX_CHECKPOINTS - 1) { history.remember(it, 0) }
        assertEquals(0, history[first])
        history.remember(1, 0)
        assertNull(history[first])
    }
}
