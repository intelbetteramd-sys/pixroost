package app.pixroost.library.data

import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryPage
import app.pixroost.library.domain.model.LibraryQuery
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

class LibraryTimelineTest {
    private val fixture = LibraryFixture()
    private val library get() = fixture.library
    private val newYork = TimeZone.of("America/New_York")

    @AfterTest
    fun tearDown() = fixture.close()

    @Test
    fun `timeline and deep seek agree with filtered pages in a 50000 asset SQLite library`() = runTest {
        seedLargeLibrary()
        val query = LibraryQuery(LibraryFilter.Videos)
        val march = LocalDate(2026, 3, 1)
        val timeline = library.getTimeline(newYork, query)

        assertEquals(listOf(LocalDate(2026, 5, 1), LocalDate(2026, 4, 1), march, null), timeline.map { it.monthStart })
        assertEquals(listOf(24_886L, 4L, 100L, 10L), timeline.map { it.count })
        assertEquals(25_000L, timeline.sumOf { it.count })
        assertEquals(listOf(49_980L, 208L, 200L, 50_000L), timeline.map { it.anchorCursor.assetId })
        assertEquals(LibraryCursor(null, 50_000), timeline.last().anchorCursor)

        val first = library.seekMonth(march, 49, newYork, query)
        assertEquals((200L downTo 104L step 2).toList(), first.assetIds())
        assertEquals(LocalDate(2026, 3, 31), first.groups.single().date)
        val second = library.getPage(5, assertNotNull(first.nextCursor), newYork, query)
        assertEquals(listOf(102L, 100L, 98L, 96L, 94L), second.assetIds())
        assertEquals(listOf(LocalDate(2026, 3, 31), march), second.groups.map { it.date })

        val unknown = library.seekMonth(null, 3, newYork, query)
        assertEquals(listOf(50_000L, 49_998L, 49_996L), unknown.assetIds())
        assertNull(unknown.groups.single().date)
        val remaining = library.getPage(200, assertNotNull(unknown.nextCursor), newYork, query)
        assertEquals((49_994L downTo 49_982L step 2).toList(), remaining.assetIds())
        assertNull(remaining.nextCursor)
    }

    @Test
    fun `local month boundaries reflect winter and summer offsets and UTC gives different counts`() = runTest {
        val source = fixture.connect()
        fixture.full(
            source,
            fixture.media(source, "feb-last", Instant.parse("2026-03-01T04:59:59.999Z")),
            fixture.media(source, "march-first", Instant.parse("2026-03-01T05:00:00Z")),
            fixture.media(source, "march-last", Instant.parse("2026-04-01T03:59:59.999Z")),
            fixture.media(source, "april-first", Instant.parse("2026-04-01T04:00:00Z")),
        )
        val march = LocalDate(2026, 3, 1)

        assertEquals(listOf(1L, 2L, 1L), library.getTimeline(newYork).map { it.count })
        assertEquals(listOf(2L, 2L), library.getTimeline(TimeZone.UTC).map { it.count })
        val entry = library.getTimeline(newYork).single { it.monthStart == march }
        val seekPage = library.seekMonth(march, 1, newYork)
        val first = seekPage.groups.single().items.single()
        assertEquals(entry.anchorCursor, LibraryCursor(first.takenAt, first.assetId))
        assertEquals("march-last", first.bestCopy.key)
    }

    @Test
    fun `a rollback across local midnight resumes the previous month`() = runTest {
        val source = fixture.connect()
        val zone = TimeZone.of("America/Goose_Bay")
        val october = LocalDate(2009, 10, 1)
        val november = LocalDate(2009, 11, 1)
        fixture.full(
            source,
            fixture.media(source, "october-before", Instant.parse("2009-11-01T02:59:59Z")),
            fixture.media(source, "november-early", Instant.parse("2009-11-01T03:00:00Z")),
            fixture.media(source, "october-rollback", Instant.parse("2009-11-01T03:30:00Z")),
        )

        val timeline = library.getTimeline(zone)
        assertEquals(listOf(november, october), timeline.map { it.monthStart })
        assertEquals(listOf(1L, 2L), timeline.map { it.count })
        val octoberPage = library.seekMonth(october, 1, zone)
        val novemberPage = library.seekMonth(november, 1, zone)
        assertEquals("october-rollback", octoberPage.groups.single().items.single().bestCopy.key)
        assertEquals("november-early", novemberPage.groups.single().items.single().bestCopy.key)
    }

    @Test
    fun `empty groups are omitted and invalid month starts are rejected`() = runTest {
        assertEquals(emptyList(), library.getTimeline(newYork))
        assertEquals(emptyList(), library.seekMonth(null, 1, newYork).groups)
        assertFailsWith<IllegalArgumentException> { library.seekMonth(LocalDate(2026, 3, 2), 1, newYork) }
        assertFailsWith<IllegalArgumentException> { library.seekMonth(null, 0, newYork) }
    }

    private suspend fun seedLargeLibrary() {
        val source = fixture.connect()
        fixture.execute(
            """
            WITH RECURSIVE sequence(id) AS (
                SELECT 1 UNION ALL SELECT id + 1 FROM sequence WHERE id < 50000
            )
            INSERT INTO asset (id, media_type, taken_at)
            SELECT id, CASE WHEN id % 2 = 0 THEN 'VIDEO' ELSE 'PHOTO' END,
                CASE
                    WHEN id = 1 THEN strftime('%s', '2026-03-01T05:00:00Z') * 1000 - 1
                    WHEN id <= 100 THEN strftime('%s', '2026-03-01T05:00:00Z') * 1000
                    WHEN id <= 200 THEN strftime('%s', '2026-04-01T04:00:00Z') * 1000 - 1
                    WHEN id <= 209 THEN strftime('%s', '2026-04-01T04:00:00Z') * 1000
                    WHEN id <= 49980 THEN strftime('%s', '2026-05-01T04:00:00Z') * 1000
                END
            FROM sequence
            """.trimIndent(),
        )
        fixture.execute(
            """
            INSERT INTO instance (asset_id, source_id, remote_key, quality, state, last_seen_at)
            SELECT id, $source, CAST(id AS TEXT), 'UNKNOWN', 'PRESENT', 0 FROM asset
            """.trimIndent(),
        )
    }

    private fun LibraryPage.assetIds(): List<Long> = groups.flatMap { group -> group.items.map { it.assetId } }
}
