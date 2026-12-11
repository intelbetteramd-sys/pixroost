package app.pixroost.library.data

import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryQuery
import app.pixroost.sources.api.domain.model.MediaType
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Instant

class LibraryDayCountTest {
    private val fixture = LibraryFixture()

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `every paginated fragment reports the whole filtered day and undated count`() = runTest {
        val source = fixture.connect()
        val date = Instant.parse("2026-12-11T12:00:00Z")
        val dated = List(9) { index ->
            fixture.media(source, "dated-$index", date).copy(
                type = if (index % 2 ==
                    0
                ) {
                    MediaType.VIDEO
                } else {
                    MediaType.PHOTO
                },
            )
        }
        fixture.full(
            source,
            *dated.toTypedArray(),
            fixture.media(source, "unknown-a"),
            fixture.media(source, "unknown-b"),
        )
        val library = fixture.library
        val first = library.getPage(4, timeZone = TimeZone.UTC)
        val second = library.getPage(4, assertNotNull(first.nextCursor), TimeZone.UTC)
        val third = library.getPage(4, assertNotNull(second.nextCursor), TimeZone.UTC)
        assertEquals(9L, first.groups.single().totalCount)
        assertEquals(5L, first.groups.single().videoCount)
        assertEquals(9L, second.groups.single().totalCount)
        assertEquals(listOf(9L, 2L), third.groups.map { it.totalCount })
        assertEquals(listOf(5L, 0L), third.groups.map { it.videoCount })
        assertEquals(listOf(1, 2), third.groups.map { it.items.size })

        val videos = library.getPage(2, timeZone = TimeZone.UTC, query = LibraryQuery(LibraryFilter.Videos))
        assertEquals(5L, videos.groups.single().totalCount)
        val rest = library.getPage(
            5,
            assertNotNull(videos.nextCursor),
            TimeZone.UTC,
            LibraryQuery(LibraryFilter.Videos),
        )
        assertEquals(5L, rest.groups.single().totalCount)
        assertEquals(5L, rest.groups.single().videoCount)
        assertEquals(3, rest.groups.single().items.size)
    }

    @Test
    fun `day count uses the requested zone and includes both sides of a daylight rollback`() = runTest {
        val source = fixture.connect()
        fixture.full(
            source,
            fixture.media(source, "previous-day", Instant.parse("2026-11-01T03:59:59Z")),
            fixture.media(source, "first-hour", Instant.parse("2026-11-01T05:30:00Z")),
            fixture.media(source, "repeated-hour", Instant.parse("2026-11-01T06:30:00Z")),
            fixture.media(source, "last-hour", Instant.parse("2026-11-02T04:59:59Z")),
            fixture.media(source, "next-day", Instant.parse("2026-11-02T05:00:00Z")),
        )
        val zone = TimeZone.of("America/New_York")
        val local = fixture.library.getPage(20, timeZone = zone).groups
        assertEquals(listOf(1L, 3L, 1L), local.map { it.totalCount })
        assertEquals(listOf(2L, 3L), fixture.library.getPage(20, timeZone = TimeZone.UTC).groups.map { it.totalCount })
    }

    @Test
    fun `a rollback across midnight counts each local date even when its groups are separated`() = runTest {
        val source = fixture.connect()
        fixture.full(
            source,
            fixture.media(source, "october-before", Instant.parse("2009-11-01T02:59:59Z")),
            fixture.media(source, "november-early", Instant.parse("2009-11-01T03:00:00Z")),
            fixture.media(source, "october-rollback", Instant.parse("2009-11-01T03:30:00Z")),
        )
        val groups = fixture.library.getPage(20, timeZone = TimeZone.of("America/Goose_Bay")).groups
        val counts = groups.associate { it.date to it.totalCount }
        assertEquals(2L, counts[LocalDate(2009, 10, 31)])
        assertEquals(1L, counts[LocalDate(2009, 11, 1)])
        assertEquals(3, groups.sumOf { it.items.size })
    }
}
