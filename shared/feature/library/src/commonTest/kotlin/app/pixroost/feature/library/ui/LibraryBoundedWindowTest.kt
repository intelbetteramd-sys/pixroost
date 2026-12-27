package app.pixroost.feature.library.ui

import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryBoundedWindowTest {
    @Test
    fun `sliding windows keep both directions contiguous and preserve the visible row`() = runTest {
        val source = pages()
        val feed = LibraryFeedController(source, backgroundScope, TimeZone.UTC)
        runCurrent()
        feed.selectFilter(LibraryFilter.AtSource(1))
        runCurrent()
        repeat(5) {
            val bottom = feed.ids().last()
            feed.move(bottom + 8)
            feed.loadMore()
            runCurrent()
            assertEquals(bottom + 8, feed.state.value.anchor?.cursor?.assetId)
            assertTrue(feed.ids().size <= 300)
        }
        assertEquals((300L downTo 1L).toList(), feed.ids())
        assertFalse(feed.state.value.hasMore)
        repeat(3) { index ->
            val top = feed.ids().first()
            feed.move(top - 10)
            runCurrent()
            assertEquals(LibraryFeedAnchor(LibraryCursor(null, top - 10), 17), feed.state.value.anchor)
            assertEquals((top + 100 downTo top - 199).toList(), feed.ids())
            assertEquals(index != 2, feed.state.value.canReturnToLatest)
        }
        assertTrue(feed.state.value.hasMore)
        feed.move(310)
        feed.loadMore()
        runCurrent()
        assertEquals((500L downTo 201L).toList(), feed.ids())
        assertEquals(LibraryFilter.AtSource(1), feed.state.value.filter)
    }

    @Test
    fun `a changed index cannot publish stale cards even transiently`() = runTest {
        val gate = CompletableDeferred<LibraryPage>()
        val source = pages()
        val feed = LibraryFeedController(source, backgroundScope, TimeZone.UTC)
        val published = mutableListOf<Long>()
        backgroundScope.launch {
            feed.state.collect {
                it.groups.firstOrNull()?.items?.firstOrNull()?.let { item -> published.add(item.assetId) }
            }
        }
        runCurrent()
        source.readPage = { _, _ -> gate.await() }
        source.invalidations.emit(Unit)
        runCurrent()
        source.readPage = { _, _ -> FeedTestData.page(null, 800) }
        source.invalidations.emit(Unit)
        runCurrent()
        gate.complete(FeedTestData.page(null, 700))
        runCurrent()
        assertFalse(700L in published)
        assertEquals(listOf(800L), feed.ids())
        assertNull(feed.state.value.error)
    }

    @Test
    fun `reversing direction during an append never discards the new anchor`() = runTest {
        val source = pages()
        val feed = LibraryFeedController(source, backgroundScope, TimeZone.UTC)
        runCurrent()
        repeat(2) {
            feed.loadMore()
            runCurrent()
        }
        feed.move(310)
        val gate = CompletableDeferred<LibraryPage>()
        val read = source.readPage
        source.readPage = { _, _ -> gate.await() }
        feed.loadMore()
        runCurrent()
        feed.move(599)
        source.readPage = read
        gate.complete(page(300))
        runCurrent()
        assertEquals(599L, feed.state.value.anchor?.cursor?.assetId)
        assertTrue(599L in feed.ids())
    }

    @Test
    fun `returning to the top during an invalidated append keeps the first page`() = runTest {
        val source = pages()
        val feed = LibraryFeedController(source, backgroundScope, TimeZone.UTC)
        runCurrent()
        repeat(2) {
            feed.loadMore()
            runCurrent()
        }
        feed.move(310)
        val gate = CompletableDeferred<LibraryPage>()
        val read = source.readPage
        source.readPage = { _, _ -> gate.await() }
        feed.loadMore()
        runCurrent()
        feed.updateViewport(null, feed.state.value.windowVersion)
        source.invalidations.emit(Unit)
        runCurrent()
        source.readPage = read
        gate.complete(page(300))
        runCurrent()
        assertEquals((600L downTo 301L).toList(), feed.ids())
        assertNull(feed.state.value.anchor)
        assertFalse(feed.state.value.canReturnToLatest)
    }

    @Test
    fun `automatic append rechecks the first visible card after a revision change`() = runTest {
        val source = pages()
        val feed = LibraryFeedController(source, backgroundScope, TimeZone.UTC)
        runCurrent()
        repeat(2) {
            feed.loadMore()
            runCurrent()
        }
        feed.move(500)
        val gate = CompletableDeferred<LibraryPage>()
        source.readPage = { _, _ -> gate.await() }
        feed.loadMore(automatic = true)
        runCurrent()
        source.readPage = { after, _ -> page(after?.assetId?.minus(1) ?: 599L) }
        source.invalidations.emit(Unit)
        runCurrent()
        gate.complete(page(300))
        runCurrent()
        assertEquals((599L downTo 300L).toList(), feed.ids())
        assertEquals(500L, feed.state.value.anchor?.cursor?.assetId)
        assertFalse(LibraryFeedPaging.canAutoAppend(feed.state.value))
        feed.loadMore()
        runCurrent()
        assertEquals((499L downTo 200L).toList(), feed.ids())
    }

    @Test
    fun `automatic prepend cannot evict the anchor after hidden photos become accessible`() = runTest {
        val gate = CompletableDeferred<LibraryPage>()
        var hidden = true
        var requests = 0
        val source = FakeLibraryFeedDataSource().apply {
            readPage = { after, _ ->
                val first = after?.assetId?.minus(1) ?: 800L
                val ids = (first downTo 1).filterNot { hidden && it in 491L..690L }.take(100)
                FeedTestData.page(null, *ids.toLongArray(), next = LibraryCursor(null, ids.last()))
            }
            readNewer = { _, _ ->
                requests++
                gate.await()
            }
        }
        val feed = LibraryFeedController(source, backgroundScope, TimeZone.UTC)
        runCurrent()
        repeat(3) {
            feed.loadMore()
            runCurrent()
        }
        feed.move(380)
        feed.move(490)
        runCurrent()
        assertEquals(1, requests)
        hidden = false
        source.invalidations.emit(Unit)
        runCurrent()
        gate.complete(page(800))
        runCurrent()
        assertEquals(1, requests)
        assertEquals((700L downTo 401L).toList(), feed.ids())
        assertEquals(490L, feed.state.value.anchor?.cursor?.assetId)
    }

    private fun pages() = FakeLibraryFeedDataSource().apply {
        readPage = { after, _ -> page(after?.assetId?.minus(1) ?: 600L) }
        readNewer = { before, query ->
            assertEquals(LibraryFilter.AtSource(1), query.filter)
            val newest = before.assetId + 100
            page(newest).copy(nextCursor = if (newest == 600L) null else LibraryCursor(null, newest))
        }
    }

    private fun page(first: Long): LibraryPage {
        val ids = LongArray(100) { first - it }
        return FeedTestData.page(null, *ids, next = if (ids.last() <= 1) null else LibraryCursor(null, ids.last()))
    }

    private fun LibraryFeedController.ids() = state.value.groups.flatMap { it.items }.map { it.assetId }

    private fun LibraryFeedController.move(id: Long) =
        updateViewport(LibraryFeedAnchor(LibraryCursor(null, id), 17), state.value.windowVersion)
}
