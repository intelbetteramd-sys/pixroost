package app.pixroost.library.domain

import app.pixroost.library.domain.model.LibraryCursor
import kotlin.test.Test
import kotlin.test.assertFailsWith

class PageValidationTest {
    @Test
    fun `page size has a positive bounded range`() {
        validatePageSize(1)
        validatePageSize(200)
        for (invalid in listOf(Int.MIN_VALUE, -1, 0, 201, Int.MAX_VALUE)) {
            assertFailsWith<IllegalArgumentException> { validatePageSize(invalid) }
        }
    }

    @Test
    fun `cursor requires a positive asset ID`() {
        assertFailsWith<IllegalArgumentException> { LibraryCursor(takenAt = null, assetId = 0) }
    }
}
