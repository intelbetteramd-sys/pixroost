package app.pixroost.feature.library.ui

import app.pixroost.library.domain.model.LibraryDateGroup
import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryDayCountsTest {
    @Test
    fun `last full day counts win while page fragments merge`() {
        val day = FeedTestData.february
        val before = LibraryDateGroup(day, listOf(FeedTestData.item(1)), totalCount = 8, videoCount = 1)
        val incoming = LibraryDateGroup(day, listOf(FeedTestData.item(2)), totalCount = 12, videoCount = 3)
        val result = appendLibraryGroups(listOf(before), listOf(incoming)).single()
        assertEquals(listOf(1L, 2L), result.items.map { it.assetId })
        assertEquals(12L, result.totalCount)
        assertEquals(3L, result.videoCount)
        assertEquals(listOf(incoming), appendLibraryGroups(emptyList(), listOf(incoming)))
    }
}
