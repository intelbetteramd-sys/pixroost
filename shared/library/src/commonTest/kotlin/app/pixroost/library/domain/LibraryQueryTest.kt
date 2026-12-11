package app.pixroost.library.domain

import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryQuery
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LibraryQueryTest {
    @Test
    fun `the default query includes all feed items`() {
        assertEquals(LibraryFilter.All, LibraryQuery().filter)
    }

    @Test
    fun `source filter validates the source ID`() {
        for (invalid in listOf(Long.MIN_VALUE, -1, 0)) {
            assertFailsWith<IllegalArgumentException> { LibraryFilter.AtSource(invalid) }
        }
        assertEquals(1L, LibraryFilter.AtSource(1).sourceId)
        assertEquals(Long.MAX_VALUE, LibraryFilter.AtSource(Long.MAX_VALUE).sourceId)
    }
}
