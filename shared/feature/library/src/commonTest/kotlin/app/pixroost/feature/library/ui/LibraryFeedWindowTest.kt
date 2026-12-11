package app.pixroost.feature.library.ui

import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryFeedWindowTest {
    @Test
    fun `passive refresh rereads only the loaded pages and retains the scroll version`() = runTest {
        val cursor = LibraryCursor(null, 2)
        var firstId = 1L
        val day = FeedTestData.february
        val data = FakeLibraryFeedDataSource().apply {
            readPage = { after, _ ->
                if (after == null) FeedTestData.page(day, firstId, 2, next = cursor) else FeedTestData.page(day, 3)
            }
        }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()
        controller.loadMore()
        runCurrent()
        val position = controller.state.value.positionVersion

        firstId = 4
        data.invalidations.emit(Unit)
        runCurrent()
        assertEquals(listOf(null, cursor, null, cursor), data.pageCalls.map { it.cursor })
        assertEquals(listOf(4L, 2L, 3L), controller.state.value.groups.single().items.map { it.assetId })
        assertEquals(position, controller.state.value.positionVersion)
    }

    @Test
    fun `invalidation during a seek waits and rereads the new month`() = runTest {
        val target = FeedTestData.january
        val seek = CompletableDeferred<LibraryPage>()
        val data = FakeLibraryFeedDataSource().apply { readMonth = { seek.await() } }
        val controller = LibraryFeedController(data, backgroundScope, TimeZone.UTC)
        runCurrent()

        controller.jumpToMonth(target)
        runCurrent()
        data.invalidations.emit(Unit)
        runCurrent()
        assertEquals(listOf<LocalDate?>(target), data.seekCalls)

        seek.complete(FeedTestData.page(target, 7))
        runCurrent()
        assertEquals(listOf<LocalDate?>(target, target), data.seekCalls)
        assertEquals(1, data.pageCalls.size)
        assertEquals(target, controller.state.value.groups.single().date)
        assertEquals(1L, controller.state.value.positionVersion)
    }
}
