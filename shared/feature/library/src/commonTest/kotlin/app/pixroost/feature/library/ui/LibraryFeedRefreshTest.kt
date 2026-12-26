package app.pixroost.feature.library.ui

import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryPage
import app.pixroost.library.domain.model.LibraryTimelineEntry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryFeedRefreshTest {
    @Test
    fun `return to latest keeps the source after repeated undated insertions and refreshes`() = runTest {
        var newest = 300L
        val filter = LibraryFilter.AtSource(1)
        val data = FakeLibraryFeedDataSource().apply {
            timeline = listOf(LibraryTimelineEntry(null, newest, LibraryCursor(null, newest)))
            readPage = { after, _ ->
                val first = after?.assetId?.minus(1) ?: newest
                FeedTestData.page(null, *LongArray(100) { first - it })
            }
        }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        controller.selectFilter(filter)
        runCurrent()
        val anchor = LibraryFeedAnchor(LibraryCursor(null, 250), 17)
        controller.updateViewport(anchor, controller.state.value.windowVersion)
        runCurrent()
        for (latest in listOf(400L, 500L, 500L)) {
            newest = latest
            data.timeline = listOf(LibraryTimelineEntry(null, latest, LibraryCursor(null, latest)))
            data.invalidations.emit(Unit)
            runCurrent()
            assertEquals(anchor, controller.state.value.anchor)
            assertTrue(controller.state.value.canReturnToLatest)
        }
        val reads = data.pageCalls.size
        controller.selectFilter(filter)
        runCurrent()
        assertEquals(500L, controller.state.value.groups.single().items.first().assetId)
        assertEquals(reads + 1, data.pageCalls.size)
        assertNull(data.pageCalls.last().cursor)
        assertEquals(filter, data.pageCalls.last().query.filter)
        assertFalse(controller.state.value.canReturnToLatest)
        assertNull(controller.state.value.anchor)
    }

    @Test
    fun `movement during a displaced window read retains the most recent card`() =
        verifyMovementDuringRead(returnToTop = false)

    @Test
    fun `return to top during the follow up read restores the original window`() =
        verifyMovementDuringRead(returnToTop = true)

    private fun verifyMovementDuringRead(returnToTop: Boolean) = runTest {
        var newest = 300L
        val delayed = CompletableDeferred<Unit>()
        val followUp = CompletableDeferred<Unit>()
        val data = FakeLibraryFeedDataSource().apply {
            readPage = { after, _ ->
                if (after?.assetId == 265L) delayed.await()
                if (after?.assetId == 289L) followUp.await()
                val first = after?.assetId?.minus(1) ?: newest
                FeedTestData.page(null, *LongArray(100) { first - it })
            }
        }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        val version = controller.state.value.windowVersion
        controller.updateViewport(LibraryFeedAnchor(LibraryCursor(null, 264), 3), version)
        newest = 400L
        data.invalidations.emit(Unit)
        runCurrent()
        assertEquals(265L, data.pageCalls.last().cursor?.assetId)
        val moved = LibraryFeedAnchor(LibraryCursor(null, 288), 17)
        controller.updateViewport(moved, version)
        delayed.complete(Unit)
        runCurrent()
        assertEquals(listOf(null, null, 265L, 289L), data.pageCalls.map { it.cursor?.assetId })
        if (returnToTop) controller.updateViewport(null, version)
        followUp.complete(Unit)
        runCurrent()
        val state = controller.state.value
        assertEquals(if (returnToTop) null else moved, state.anchor)
        assertEquals(if (returnToTop) 400L else 288L, state.groups.single().items.first().assetId)
        assertEquals(if (returnToTop) 5 else 4, data.pageCalls.size)
    }

    @Test
    fun `a density selection during a passive refresh remains selected after its result`() = runTest {
        val pending = CompletableDeferred<LibraryPage>()
        val data = FakeLibraryFeedDataSource()
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        data.readPage = { _, _ -> pending.await() }
        data.invalidations.emit(Unit)
        runCurrent()
        controller.selectDensity(6)
        runCurrent()
        pending.complete(FeedTestData.page(FeedTestData.february, 1))
        runCurrent()
        assertEquals(6, controller.state.value.selectedColumns)
    }

    @Test
    fun `a full page inserted before the anchor rebases with one bounded read`() = runTest {
        var newest = 300L
        val data = FakeLibraryFeedDataSource().apply {
            readPage = { after, _ ->
                val first = after?.assetId?.minus(1) ?: newest
                val ids = LongArray(100) { first - it }
                FeedTestData.page(FeedTestData.february, *ids, next = LibraryCursor(null, ids.last()))
            }
        }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        val anchor = LibraryFeedAnchor(LibraryCursor(null, 250), 17)
        controller.updateViewport(anchor, controller.state.value.windowVersion)
        runCurrent()
        newest = 400
        data.invalidations.emit(Unit)
        runCurrent()

        assertEquals(listOf(null, null, LibraryCursor(null, 251)), data.pageCalls.map { it.cursor })
        assertEquals(250L, controller.state.value.groups.single().items.first().assetId)
        assertEquals(100, controller.state.value.groups.single().items.size)
        assertEquals(anchor, controller.state.value.anchor)
        assertEquals(0L, controller.state.value.positionVersion)
        assertTrue(controller.state.value.canReturnToLatest)
        controller.selectFilter(LibraryFilter.All)
        runCurrent()
        assertEquals(400L, controller.state.value.groups.single().items.first().assetId)
        assertNull(controller.state.value.anchor)
        assertFalse(controller.state.value.canReturnToLatest)
        assertEquals(1L, controller.state.value.positionVersion)
    }

    @Test
    fun `removing the selected months final card falls back to the remaining latest month`() = runTest {
        val data = FakeLibraryFeedDataSource()
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        controller.jumpToMonth(FeedTestData.january)
        runCurrent()
        val position = controller.state.value.positionVersion

        data.readMonth = { LibraryPage(emptyList(), null) }
        data.invalidations.emit(Unit)
        runCurrent()
        assertEquals(FeedTestData.february, controller.state.value.groups.single().date)
        assertEquals(position + 1, controller.state.value.positionVersion)
        assertFalse(controller.state.value.startAtMonth)
        assertNull(controller.state.value.anchor)
        assertEquals(2, data.pageCalls.size)
    }

    @Test
    fun `seek interrupting a passive refresh updates metadata for the chosen window`() = runTest {
        val pending = CompletableDeferred<LibraryPage>()
        val data = FakeLibraryFeedDataSource()
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        data.readPage = { _, _ -> pending.await() }
        data.invalidations.emit(Unit)
        runCurrent()

        data.timeline = data.timeline.take(1).map { it.copy(count = 9) }
        data.sources = data.sources.map { it.copy(title = "Updated source", itemCount = 9) }
        controller.jumpToMonth(FeedTestData.january)
        runCurrent()
        assertEquals(FeedTestData.january, controller.state.value.groups.single().date)
        assertEquals(9L, controller.state.value.totalCount)
        assertEquals(data.timeline, controller.state.value.timeline)
        assertEquals(data.sources, controller.state.value.sources)
        assertFalse(controller.state.value.loading)
        pending.complete(FeedTestData.page(FeedTestData.february, 99))
        runCurrent()
        assertEquals(FeedTestData.january, controller.state.value.groups.single().date)
    }
}
