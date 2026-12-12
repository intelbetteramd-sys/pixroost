package app.pixroost.feature.library.ui

import androidx.compose.ui.graphics.ImageBitmap
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.feature.library.ui.model.LibraryPhotoAccess
import app.pixroost.library.domain.model.LibraryOriginal
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryPhotoControllerTest {
    @Test
    fun `closing discards an uncancellable late image`() = runTest {
        var pending: Continuation<AppResult<ImageBitmap>>? = null
        val controller = LibraryPhotoController({ flowOf(original(it)) }, {
            suspendCoroutine { pending = it }
        }, backgroundScope)
        controller.open(FeedTestData.item(1), LibraryPhotoAccess())
        runCurrent()
        controller.close()
        runCurrent()
        assertNotNull(pending).resume(AppResult.Success(ImageBitmap(2, 2)))
        runCurrent()
        assertNull(controller.state.value.selectedItem)
        assertNull(controller.state.value.image)
    }

    @Test
    fun `a newer selection cannot receive the previous decoded image`() = runTest {
        var pending: Continuation<AppResult<ImageBitmap>>? = null
        val newer = ImageBitmap(3, 3)
        val controller = LibraryPhotoController({ flowOf(original(it)) }, { source ->
            if (source.assetId == 1L) suspendCoroutine { pending = it } else AppResult.Success(newer)
        }, backgroundScope)
        controller.open(FeedTestData.item(1), LibraryPhotoAccess())
        runCurrent()
        controller.open(FeedTestData.item(2), LibraryPhotoAccess())
        runCurrent()
        assertNotNull(pending).resume(AppResult.Success(ImageBitmap(2, 2)))
        runCurrent()
        assertEquals(2L, controller.state.value.selectedItem?.assetId)
        assertSame(newer, controller.state.value.image)
    }

    @Test
    fun `an access change clears the old image before revalidation can fail`() = runTest {
        var allowed = true
        val controller = LibraryPhotoController({ flowOf(original(it)) }, {
            if (allowed) AppResult.Success(ImageBitmap(2, 2)) else AppResult.Failure(PermissionDeniedError())
        }, backgroundScope)
        controller.open(FeedTestData.item(1), LibraryPhotoAccess())
        runCurrent()
        assertNotNull(controller.state.value.image)
        allowed = false
        controller.updateAccess(LibraryPhotoAccess(permissionEpoch = 1))
        assertNull(controller.state.value.image)
        runCurrent()
        assertIs<PermissionDeniedError>(controller.state.value.error)
        assertNull(controller.state.value.image)
    }

    @Test
    fun `paused and blocked photos do not retain or start an original read`() = runTest {
        var reads = 0
        val controller = LibraryPhotoController({ flowOf(original(it)) }, {
            reads++
            AppResult.Success(ImageBitmap(2, 2))
        }, backgroundScope)
        controller.open(FeedTestData.item(1), LibraryPhotoAccess(), enabled = false)
        runCurrent()
        assertEquals(0, reads)
        controller.updateAccess(LibraryPhotoAccess(permissionEpoch = 1))
        runCurrent()
        assertEquals(1, reads)
        controller.pause()
        assertNull(controller.state.value.image)
        assertFalse(controller.state.value.loading)
        assertNotNull(controller.state.value.selectedItem)
        controller.updateAccess(LibraryPhotoAccess(permissionEpoch = 2))
        runCurrent()
        assertEquals(2, reads)
    }

    @Test
    fun `losing the indexed original clears its previously decoded image`() = runTest {
        val candidate = MutableStateFlow<LibraryOriginal?>(original(1))
        val controller = LibraryPhotoController({ candidate }, {
            AppResult.Success(ImageBitmap(2, 2))
        }, backgroundScope)
        controller.open(FeedTestData.item(1), LibraryPhotoAccess())
        runCurrent()
        assertNotNull(controller.state.value.image)
        candidate.value = null
        runCurrent()
        assertNull(controller.state.value.image)
        assertIs<NotFoundError>(controller.state.value.error)
    }

    private fun original(id: Long) =
        LibraryOriginal(id, RemoteRef(1, "$id.jpg", "revision-1"), MediaType.PHOTO, "$id.jpg")
}
