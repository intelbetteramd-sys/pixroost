package app.pixroost.feature.library.ui

import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.StorageError
import app.pixroost.feature.library.data.LibraryDetailsDataSource
import app.pixroost.feature.library.ui.model.LibraryDetailsState
import app.pixroost.library.domain.model.LibraryAssetDetails
import app.pixroost.library.domain.model.LibraryItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryDetailsControllerTest {
    @Test
    fun `a late result cannot replace a newer selection`() = runTest {
        val first = FeedTestData.item(1)
        val second = FeedTestData.item(2)
        var pending: Continuation<LibraryAssetDetails?>? = null
        val data = LibraryDetailsDataSource { id ->
            if (id == first.assetId) {
                flowOf(Unit).map { suspendCoroutine { pending = it } }
            } else {
                flowOf(details(second))
            }
        }
        val controller = LibraryDetailsController(data, backgroundScope)

        controller.open(first)
        runCurrent()
        assertTrue(controller.state.value.loading)
        controller.open(second)
        runCurrent()
        assertEquals(details(second), controller.state.value.details)

        assertNotNull(pending).resume(details(first))
        runCurrent()
        assertEquals(LibraryDetailsState(selectedItem = second, details = details(second)), controller.state.value)
    }

    @Test
    fun `closing and reopening the same asset discards the previous read`() = runTest {
        val item = FeedTestData.item(1)
        val latest = details(item).copy(previewItem = null)
        var pending: Continuation<LibraryAssetDetails?>? = null
        var reads = 0
        val data = LibraryDetailsDataSource {
            if (++reads == 1) {
                flowOf(Unit).map { suspendCoroutine { pending = it } }
            } else {
                flowOf(latest)
            }
        }
        val controller = LibraryDetailsController(data, backgroundScope)

        controller.open(item)
        runCurrent()
        controller.close()
        runCurrent()
        assertEquals(LibraryDetailsState(), controller.state.value)
        controller.retry()
        controller.open(item)
        runCurrent()
        assertEquals(2, reads)
        assertEquals(latest, controller.state.value.details)

        assertNotNull(pending).resumeWithException(IllegalStateException("Outdated read"))
        runCurrent()
        assertEquals(LibraryDetailsState(selectedItem = item, details = latest), controller.state.value)
    }

    @Test
    fun `live changes clear the preview and missing details can be retried`() = runTest {
        val item = FeedTestData.item(1)
        val current = MutableStateFlow<LibraryAssetDetails?>(details(item))
        var reads = 0
        val controller = LibraryDetailsController(
            LibraryDetailsDataSource {
                reads++
                current
            },
            backgroundScope,
        )
        controller.open(item)
        runCurrent()
        assertEquals(item, controller.state.value.details?.previewItem)

        current.value = details(item).copy(previewItem = null)
        runCurrent()
        assertNotNull(controller.state.value.details)
        assertNull(controller.state.value.details?.previewItem)

        current.value = null
        runCurrent()
        assertEquals(item, controller.state.value.selectedItem)
        assertNull(controller.state.value.details)
        assertIs<NotFoundError>(controller.state.value.error)
        assertFalse(controller.state.value.loading)

        controller.retry()
        runCurrent()
        assertEquals(2, reads)
        assertIs<NotFoundError>(controller.state.value.error)
        current.value = details(item)
        runCurrent()
        assertEquals(LibraryDetailsState(selectedItem = item, details = details(item)), controller.state.value)
    }

    @Test
    fun `flow failure clears previous details and retry starts a fresh observation`() = runTest {
        val item = FeedTestData.item(1)
        val failure = IllegalStateException("Read failed")
        var shouldFail = true
        val controller = LibraryDetailsController(
            LibraryDetailsDataSource {
                flow {
                    emit(details(item))
                    if (shouldFail) throw failure
                }
            },
            backgroundScope,
        )
        controller.open(item)
        runCurrent()
        assertEquals(LibraryDetailsState(selectedItem = item, error = StorageError(failure)), controller.state.value)

        shouldFail = false
        controller.retry()
        runCurrent()
        assertEquals(LibraryDetailsState(selectedItem = item, details = details(item)), controller.state.value)
    }

    @Test
    fun `closing and disposing the owner cancel observations without setting an error`() = runTest {
        val item = FeedTestData.item(1)
        var cancelled = 0
        val controller = LibraryDetailsController(
            LibraryDetailsDataSource {
                flow {
                    try {
                        emit(details(item))
                        awaitCancellation()
                    } finally {
                        cancelled++
                    }
                }
            },
            backgroundScope,
        )
        controller.open(item)
        runCurrent()
        controller.close()
        runCurrent()
        assertEquals(1, cancelled)
        assertEquals(LibraryDetailsState(), controller.state.value)

        controller.open(item)
        runCurrent()
        backgroundScope.cancel()
        runCurrent()
        assertEquals(2, cancelled)
        assertNull(controller.state.value.error)
    }

    private fun details(item: LibraryItem) = LibraryAssetDetails(
        assetId = item.assetId,
        type = item.type,
        takenAt = item.takenAt,
        width = item.width,
        height = item.height,
        durationMillis = item.durationMillis,
        copies = emptyList(),
        previewItem = item,
    )
}
