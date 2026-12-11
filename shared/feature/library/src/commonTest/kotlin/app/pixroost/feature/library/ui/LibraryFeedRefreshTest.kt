package app.pixroost.feature.library.ui

import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryFeedRefreshTest {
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
        controller.updateViewport(anchor)
        runCurrent()
        newest = 400
        data.invalidations.emit(Unit)
        runCurrent()

        assertEquals(listOf(null, null, LibraryCursor(null, 251)), data.pageCalls.map { it.cursor })
        assertEquals(250L, controller.state.value.groups.single().items.first().assetId)
        assertEquals(100, controller.state.value.groups.single().items.size)
        assertEquals(anchor, controller.state.value.anchor)
        assertEquals(0L, controller.state.value.positionVersion)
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
