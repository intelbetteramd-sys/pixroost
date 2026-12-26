package app.pixroost.feature.library.ui

import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryFeedCommandTest {
    @Test
    fun rapidCommandsKeepCallOrderWhenDispatchedWorkRunsBackwards() {
        val dispatcher = ReverseDispatcher()
        val scope = CoroutineScope(dispatcher)
        try {
            val data = FakeLibraryFeedDataSource()
            val controller = LibraryFeedController(data, scope, TimeZone.UTC)
            dispatcher.drain()
            val reads = data.pageCalls.size
            controller.selectFilter(LibraryFilter.Videos)
            controller.selectFilter(LibraryFilter.All)
            controller.selectDensity(6)
            controller.selectDensity(3)
            assertEquals(reads, data.pageCalls.size)
            assertTrue(controller.state.value.loading)
            dispatcher.drain()
            assertEquals(reads + 1, data.pageCalls.size)
            assertEquals(LibraryFilter.All, data.pageCalls.last().query.filter)
            assertEquals(LibraryFilter.All, controller.state.value.filter)
            assertEquals(3, controller.state.value.selectedColumns)

            val version = controller.state.value.windowVersion
            val last = LibraryFeedAnchor(LibraryCursor(null, 1), 17)
            controller.updateViewport(last.copy(scrollOffset = 5), version)
            controller.updateViewport(last, version)
            dispatcher.drain()
            assertEquals(last, controller.state.value.anchor)
        } finally {
            scope.cancel()
            dispatcher.drain()
        }
    }

    @Test
    fun oldReportsCannotOverwriteTheSameAssetAfterAFilterRoundTrip() = runTest {
        val controller = LibraryFeedController(FakeLibraryFeedDataSource(), backgroundScope, TimeZone.UTC)
        runCurrent()
        val original = controller.state.value.windowVersion
        val old = LibraryFeedAnchor(LibraryCursor(null, 1), 17)
        controller.updateViewport(old, original)
        controller.selectFilter(LibraryFilter.Videos)
        controller.updateViewport(old, original)
        assertNull(controller.state.value.anchor)
        val loading = controller.state.value.windowVersion
        runCurrent()
        val videos = controller.state.value.windowVersion
        controller.selectFilter(LibraryFilter.All)
        runCurrent()

        val latest = old.copy(scrollOffset = 42)
        controller.updateViewport(latest, controller.state.value.windowVersion)
        controller.updateViewport(old, original)
        controller.updateViewport(null, loading)
        controller.updateViewport(null, videos)
        runCurrent()
        assertEquals(latest, controller.state.value.anchor)
    }

    @Test
    fun returningToTheTopDuringAppendClearsThePreviousAnchor() = runTest {
        val pending = CompletableDeferred<LibraryPage>()
        val cursor = LibraryCursor(null, 1)
        val data = FakeLibraryFeedDataSource().apply {
            readPage = { after, _ ->
                if (after == null) FeedTestData.page(null, 1, next = cursor) else pending.await()
            }
        }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        val version = controller.state.value.windowVersion
        controller.updateViewport(LibraryFeedAnchor(cursor, 17), version)
        controller.loadMore()
        runCurrent()
        controller.updateViewport(null, version)
        pending.complete(FeedTestData.page(null, 2))
        runCurrent()
        assertNull(controller.state.value.anchor)
    }

    private class ReverseDispatcher : CoroutineDispatcher() {
        private val pending = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            pending.addLast(block)
        }

        fun drain() {
            while (pending.isNotEmpty()) pending.removeLast().run()
        }
    }
}
