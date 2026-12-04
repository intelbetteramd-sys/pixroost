package app.pixroost.library.domain

import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class GroupByCaptureDateTest {
    @Test
    fun `capture days follow the requested zone and unknown dates stay null`() {
        val items = listOf(
            item(5, Instant.parse("2026-02-01T04:00:00Z")),
            item(4, Instant.parse("2026-01-31T23:10:00Z")),
            item(3, Instant.parse("2026-01-31T21:59:59Z")),
            item(2, null),
            item(1, null),
        )

        val groups = groupByCaptureDate(items, TimeZone.of("+02:00"))

        assertEquals(listOf(LocalDate(2026, 2, 1), LocalDate(2026, 1, 31), null), groups.map { it.date })
        val idsByDay = groups.map { day -> day.items.map { it.assetId } }
        assertEquals(listOf(listOf(5L, 4L), listOf(3L), listOf(2L, 1L)), idsByDay)
    }

    private fun item(id: Long, time: Instant?) =
        LibraryItem(id, MediaType.PHOTO, time, null, null, null, RemoteRef(1, "key-$id"))
}
