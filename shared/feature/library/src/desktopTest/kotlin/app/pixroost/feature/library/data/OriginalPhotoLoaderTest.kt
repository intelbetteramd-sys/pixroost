package app.pixroost.feature.library.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.feature.library.data.OriginalPhotoTestFixtures.encoded
import app.pixroost.feature.library.data.OriginalPhotoTestFixtures.loader
import app.pixroost.feature.library.data.OriginalPhotoTestFixtures.original
import app.pixroost.feature.library.data.OriginalPhotoTestFixtures.rotatedJpeg
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.previews.domain.PreviewSource
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.coroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class OriginalPhotoLoaderTest {
    @Test
    fun `preview sources without bounded original support are rejected`() = runTest {
        val source = OriginalPhotoTestSource(encoded("png", 4, 4))
        val previewOnly = object : PreviewSource by source {}
        val loader = OriginalPhotoLoader(PreviewSourceResolver { previewOnly }, StandardTestDispatcher(testScheduler))

        assertIs<UnsupportedOperationError>(assertIs<AppResult.Failure>(loader.load(original(source))).error)
        assertTrue(source.events.isEmpty())
    }

    @Test
    fun `real PNG is subsampled and every stream is closed before live revalidation`() = runTest {
        val source = OriginalPhotoTestSource(encoded("png", 3001, 11))
        val result = loader(source).load(original(source))
        val bitmap = assertIs<AppResult.Success<ImageBitmap>>(result).value

        assertEquals(1501, bitmap.width)
        assertEquals(6, bitmap.height)
        assertEquals(listOf("validate", "open", "close", "validate"), source.events)
    }

    @Test
    fun `real JPEG EXIF rotates pixels and swaps axes`() = runTest {
        val source = OriginalPhotoTestSource(rotatedJpeg())
        val bitmap = assertIs<AppResult.Success<ImageBitmap>>(loader(source).load(original(source))).value

        assertEquals(12, bitmap.width)
        assertEquals(24, bitmap.height)
        val pixels = bitmap.toPixelMap()
        val top = pixels[6, 3]
        val bottom = pixels[6, 20]
        assertTrue(top.red > 0.8f && top.blue < 0.2f)
        assertTrue(bottom.blue > 0.8f && bottom.red < 0.2f)
        assertEquals(listOf("validate", "open", "close", "validate"), source.events)
    }

    @Test
    fun `rejects unknown formats and limits source dimensions before decoding`() = runTest {
        for (encoded in listOf(encoded("gif", 4, 4), encoded("png", 20_000, 1))) {
            val source = OriginalPhotoTestSource(encoded)
            val result = assertIs<AppResult.Failure>(loader(source).load(original(source)))
            assertIs<UnsupportedOperationError>(result.error)
            assertEquals(listOf("validate", "open", "close"), source.events)
        }
    }

    @Test
    fun `unsupported types and missing or stale references never open streams`() = runTest {
        val source = OriginalPhotoTestSource(ByteArray(0))
        val loader = loader(source)
        val original = original(source)
        for (type in listOf(MediaType.VIDEO, MediaType.LIVE_PHOTO)) {
            val result = assertIs<AppResult.Failure>(loader.load(original.copy(type = type)))
            assertIs<UnsupportedOperationError>(result.error)
        }
        val unpinned = assertIs<AppResult.Failure>(loader.load(original.copy(ref = original.ref.copy(revision = null))))
        assertIs<NotFoundError>(unpinned.error)
        assertTrue(source.events.isEmpty())

        source.validation = { AppResult.Success(it.copy(revision = "r2")) }
        val stale = assertIs<AppResult.Failure>(loader.load(original))
        assertIs<NotFoundError>(stale.error)
        assertEquals(listOf("validate"), source.events)
    }

    @Test
    fun `revision change or access revocation after decode discards the result`() = runTest {
        val permissionDenied = AppResult.Failure(PermissionDeniedError())
        val revoked = OriginalPhotoTestSource(encoded("png", 4, 4))
        revoked.validation = { if ("close" in revoked.events) permissionDenied else AppResult.Success(it) }
        assertEquals(permissionDenied, loader(revoked).load(original(revoked)))
        assertEquals(listOf("validate", "open", "close", "validate"), revoked.events)

        val changed = OriginalPhotoTestSource(encoded("png", 4, 4))
        changed.validation = {
            AppResult.Success(if ("close" in changed.events) it.copy(revision = "r2") else it)
        }
        val result = assertIs<AppResult.Failure>(loader(changed).load(original(changed)))
        assertIs<NotFoundError>(result.error)
        assertEquals(listOf("validate", "open", "close", "validate"), changed.events)
    }

    @Test
    fun `original open exports a typed access error without a thumbnail fallback`() = runTest {
        val source = OriginalPhotoTestSource(ByteArray(0))
        val denied = AppResult.Failure(PermissionDeniedError())
        source.openingFailure = denied

        assertEquals(denied, loader(source).load(original(source)))
        assertEquals(listOf("validate", "open"), source.events)
    }

    @Test
    fun `connection disappearing during a read discards decoded pixels`() = runTest {
        val source = OriginalPhotoTestSource(encoded("png", 4, 4))
        var connected: PreviewSource? = source
        val loader = OriginalPhotoLoader(PreviewSourceResolver { connected }, StandardTestDispatcher(testScheduler))
        source.readStarted = { connected = null }

        assertIs<NotFoundError>(assertIs<AppResult.Failure>(loader.load(original(source))).error)
        assertEquals(listOf("validate", "open", "close"), source.events)
    }

    @Test
    fun `cancellation during an encoded read propagates and closes the stream`() = runTest {
        val source = OriginalPhotoTestSource(encoded("png", 24, 12))
        val loader = loader(source)
        val loading = async {
            val context = coroutineContext
            source.readStarted = { context.cancel() }
            loader.load(original(source))
        }

        assertFailsWith<CancellationException> { loading.await() }
        assertEquals(listOf("validate", "open", "close"), source.events)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `concurrent requests share one slot until canceled work finishes`() = runTest {
        val source = OriginalPhotoTestSource(encoded("png", 4, 4))
        val loader = loader(source)
        val checking = CompletableDeferred<Unit>()
        source.validation = {
            if (source.events.count { event -> event == "validate" } == 2) {
                checking.complete(Unit)
                awaitCancellation()
            }
            AppResult.Success(it)
        }
        val first = async { loader.load(original(source)) }
        checking.await()
        val second = async { loader.load(original(source)) }
        runCurrent()
        assertEquals(1, source.events.count { it == "open" })

        first.cancel()
        assertIs<AppResult.Success<ImageBitmap>>(second.await())
        assertEquals(2, source.events.count { it == "open" })
        assertEquals(2, source.events.count { it == "close" })
    }
}
