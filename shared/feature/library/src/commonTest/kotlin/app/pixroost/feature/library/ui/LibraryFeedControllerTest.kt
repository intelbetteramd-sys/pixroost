package app.pixroost.feature.library.ui

import app.pixroost.core.result.UnexpectedError
import app.pixroost.feature.library.data.LibraryFeedDataSource
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryFeedControllerTest {
    @Test
    fun `retry consumes invalidations received before the new read`() = runTest {
        val data = FakeLibraryFeedDataSource().apply { readPage = { _, _ -> error("Offline") } }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        assertNotNull(controller.state.value.error)
        data.invalidations.emit(Unit)
        runCurrent()
        assertEquals(1, data.pageCalls.size)
        data.readPage = { _, _ -> FeedTestData.page(null, 42) }
        repeat(3) { controller.retry() }
        runCurrent()
        assertEquals(2, data.pageCalls.size)
        assertNull(controller.state.value.error)
        data.invalidations.emit(Unit)
        runCurrent()
        assertEquals(3, data.pageCalls.size)
    }

    @Test
    fun `a filter change after observer failure reattaches once and keeps future changes`() = runTest {
        val fake = FakeLibraryFeedDataSource()
        val ready = CompletableDeferred<Unit>()
        var attempts = 0
        val data = object : LibraryFeedDataSource by fake {
            override fun observeInvalidation(): Flow<Unit> = flow {
                check(++attempts > 1)
                ready.await()
                emitAll(fake.invalidations)
            }
        }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        assertNotNull(controller.state.value.error)
        controller.selectFilter(LibraryFilter.Videos)
        repeat(3) { controller.retry() }
        runCurrent()
        assertEquals(2, attempts)
        assertTrue(fake.pageCalls.isEmpty())
        ready.complete(Unit)
        runCurrent()
        assertEquals(LibraryFilter.Videos, fake.pageCalls.single().query.filter)
        assertNull(controller.state.value.error)
        fake.invalidations.emit(Unit)
        runCurrent()
        assertEquals(2, fake.pageCalls.size)
    }

    @Test
    fun `invalidation after an append failure reads each page just once on retry`() = runTest {
        val cursor = LibraryCursor(null, 3)
        var fail = true
        val data = FakeLibraryFeedDataSource().apply {
            readPage = { after, _ ->
                if (after == null) {
                    FeedTestData.page(null, 3, next = cursor)
                } else {
                    check(!fail)
                    FeedTestData.page(null, 2)
                }
            }
        }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        controller.loadMore()
        runCurrent()
        assertNotNull(controller.state.value.error)
        data.invalidations.emit(Unit)
        runCurrent()
        fail = false
        controller.retry()
        runCurrent()
        assertEquals(listOf(null, cursor, null, cursor), data.pageCalls.map { it.cursor })
        assertEquals(listOf(3L, 2L), controller.state.value.groups.single().items.map { it.assetId })
    }

    @Test
    fun `subscription failure preserves the failed seek until the user retries`() = runTest {
        val stop = CompletableDeferred<Unit>()
        var attempts = 0
        val fake = FakeLibraryFeedDataSource().apply { readMonth = { error("Unavailable") } }
        val data = object : LibraryFeedDataSource by fake {
            override fun observeInvalidation(): Flow<Unit> = flow {
                if (++attempts == 1) {
                    emit(Unit)
                    stop.await()
                    error("Observer stopped")
                }
                emitAll(fake.invalidations)
            }
        }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        controller.jumpToMonth(FeedTestData.january)
        runCurrent()
        assertNotNull(controller.state.value.error)
        stop.complete(Unit)
        runCurrent()
        fake.readMonth = { FeedTestData.page(it, 55) }
        controller.retry()
        runCurrent()
        assertEquals(2, attempts)
        assertEquals(listOf<LocalDate?>(FeedTestData.january, FeedTestData.january), fake.seekCalls)
        assertEquals(1, fake.pageCalls.size)
        assertEquals(55L, controller.state.value.groups.single().items.single().assetId)
    }

    @Test
    fun returningToLoadedPhotoDropsFailedWindowAndResumesInvalidations() = runTest {
        val data = FakeLibraryFeedDataSource().apply {
            readPage = { cursor, _ ->
                check(cursor == null) { "Unavailable second window" }
                FeedTestData.page(null, 1)
            }
        }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        controller.photos.reveal(FeedTestData.item(2))
        runCurrent()
        assertNotNull(controller.state.value.error)
        controller.photos.reveal(FeedTestData.item(1))
        runCurrent()
        assertNull(controller.state.value.error)
        val reads = data.pageCalls.size
        controller.retry()
        runCurrent()
        assertEquals(reads, data.pageCalls.size)
        data.invalidations.emit(Unit)
        runCurrent()
        assertEquals(reads + 1, data.pageCalls.size)
        assertNull(data.pageCalls.last().cursor)
    }

    @Test
    fun `loads one append at a time and merges a day across pages`() = runTest {
        val cursor = LibraryCursor(null, 1)
        val append = CompletableDeferred<LibraryPage>()
        val data = FakeLibraryFeedDataSource().apply {
            readPage = { after, _ ->
                if (after == null) FeedTestData.page(FeedTestData.february, 1, next = cursor) else append.await()
            }
        }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        assertEquals(50_000L, controller.state.value.totalCount)
        assertTrue(controller.state.value.hasMore)
        repeat(3) { controller.loadMore() }
        runCurrent()
        assertEquals(listOf(null, cursor), data.pageCalls.map { it.cursor })
        assertTrue(data.pageCalls.all { it.pageSize in 1..200 && it.timeZone == TimeZone.UTC })

        append.complete(FeedTestData.page(FeedTestData.february, 1, 2))
        runCurrent()
        assertEquals(listOf(1L, 2L), controller.state.value.groups.single().items.map { it.assetId })
        assertFalse(controller.state.value.hasMore)
    }

    @Test
    fun `changing filter replaces the window even if an old append returns after cancellation`() = runTest {
        var oldRead: Continuation<LibraryPage>? = null
        val data = FakeLibraryFeedDataSource().apply {
            readPage = { cursor, query ->
                when {
                    cursor != null -> suspendCoroutine { oldRead = it }
                    query.filter == LibraryFilter.Videos -> FeedTestData.page(FeedTestData.january, 3)
                    else -> FeedTestData.page(FeedTestData.february, 1, next = LibraryCursor(null, 1))
                }
            }
        }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        controller.loadMore()
        runCurrent()
        controller.selectFilter(LibraryFilter.Videos)
        runCurrent()
        assertNotNull(oldRead).resume(FeedTestData.page(FeedTestData.february, 2))
        runCurrent()
        assertEquals(LibraryFilter.Videos, controller.state.value.filter)
        assertEquals(3L, controller.state.value.groups.single().items.single().assetId)
        assertNull(controller.state.value.error)
        assertNull(data.pageCalls.last().cursor)
    }

    @Test
    fun `retry and invalidation read the selected undated window without moving its position`() = runTest {
        val data = FakeLibraryFeedDataSource().apply {
            readMonth = { error("Temporary read failure") }
        }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        controller.jumpToMonth(null)
        runCurrent()
        assertIs<UnexpectedError>(controller.state.value.error)

        data.readMonth = { FeedTestData.page(null, 2) }
        controller.retry()
        runCurrent()
        assertEquals(listOf<LocalDate?>(null, null), data.seekCalls)
        assertEquals(1, data.pageCalls.size)
        assertEquals(data.timeline, controller.state.value.timeline)
        assertNull(controller.state.value.groups.single().date)
        assertNull(controller.state.value.error)
        assertTrue(controller.state.value.startAtMonth)

        val positionAfterSeek = controller.state.value.positionVersion
        data.invalidations.emit(Unit)
        runCurrent()
        assertEquals(1, data.pageCalls.size)
        assertEquals(listOf<LocalDate?>(null, null, null), data.seekCalls)
        assertNull(controller.state.value.groups.single().date)
        assertEquals(positionAfterSeek, controller.state.value.positionVersion)
    }
}
