package app.pixroost.sources.previews.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.sources.api.domain.model.Capability
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.previews.domain.PreviewLoadException
import app.pixroost.sources.previews.domain.PreviewRequest
import app.pixroost.sources.previews.domain.PreviewSource
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import coil3.PlatformContext
import coil3.decode.DataSource
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.size.Precision
import coil3.size.Scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okio.Path
import okio.Path.Companion.toOkioPath
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@Suppress("TooManyFunctions") // Independent cache integration cases share the same real-loader fixture.
class PreviewDiskCacheTest {
    @Test
    fun `a caller requesting exact fill cannot upscale a bounded panorama`() = runTest {
        withCacheDirectory { directory ->
            val source = CountingPreviewSource(id = 1).apply { aspectRatio = 8 }
            val request = ImageRequest.Builder(PlatformContext.INSTANCE)
                .data(PreviewRequest(source.ref, 512))
                .size(512, 512)
                .scale(Scale.FILL)
                .precision(Precision.EXACT)
                .build()

            openLoader(directory, source).use { loader ->
                val result = assertIs<SuccessResult>(loader.imageLoader.execute(request))
                assertTrue(result.image.width <= 512 && result.image.height <= 512)
                result.assertDimensions(width = 512, height = 64)
            }
        }
    }

    @Test
    fun `disconnect during generation returns an error without publishing a disk entry`() = runTest {
        withCacheDirectory { directory ->
            val source = CountingPreviewSource(id = 1)
            var connected = true
            val request = PreviewRequest(source.ref, 32)
            val resolver = PreviewSourceResolver { id -> source.takeIf { connected && it.id == id } }
            source.afterGeneration = { connected = false }

            PreviewImageLoader(PlatformContext.INSTANCE, directory, resolver, Dispatchers.IO).use { loader ->
                val failure = assertIs<ErrorResult>(loader.execute(request))
                assertIs<NotFoundError>(assertIs<PreviewLoadException>(failure.throwable).error)
                assertEquals(1, source.generationCount)

                connected = true
                source.afterGeneration = {}
                loader.loadPreview(request).assertDimensions(width = 32, height = 16)
                assertEquals(2, source.generationCount)
                assertEquals(DataSource.DISK, loader.loadPreview(request).dataSource)
            }
        }
    }

    @Test
    fun `revision change during generation cannot publish under the requested revision`() = runTest {
        withCacheDirectory { directory ->
            val source = CountingPreviewSource(id = 1)
            val request = PreviewRequest(source.ref, 32)
            source.afterGeneration = { source.revision = "r2" }

            openLoader(directory, source).use { loader ->
                val failure = assertIs<ErrorResult>(loader.execute(request))
                assertIs<NotFoundError>(assertIs<PreviewLoadException>(failure.throwable).error)
                assertEquals(1, source.generationCount)

                // Revisit the old revision to prove that the rejected attempt left no cached PNG under its key.
                source.revision = "r1"
                source.afterGeneration = {}
                loader.loadPreview(request).assertDimensions(width = 32, height = 16)
                assertEquals(2, source.generationCount)
                assertEquals(DataSource.DISK, loader.loadPreview(request).dataSource)
            }
        }
    }

    @Test
    fun `preview is decoded from disk after the loader closes and reopens`() = runTest {
        withCacheDirectory { directory ->
            val source = CountingPreviewSource(id = 1)
            val request = PreviewRequest(source.ref, 32)

            openLoader(directory, source).use { loader ->
                loader.loadPreview(request).assertDimensions(width = 32, height = 16)
                assertEquals(1, source.generationCount)
                val cached = loader.loadPreview(request)
                assertEquals(DataSource.DISK, cached.dataSource)
                cached.assertDimensions(width = 32, height = 16)
                assertEquals(1, source.generationCount)
            }

            openLoader(directory, source).use { loader ->
                val reopened = loader.loadPreview(request)
                assertEquals(DataSource.DISK, reopened.dataSource)
                reopened.assertDimensions(width = 32, height = 16)
                assertEquals(1, source.generationCount)
            }
        }
    }

    @Test
    fun `previews for different sources revisions and sizes have separate disk entries`() = runTest {
        withCacheDirectory { directory ->
            val first = CountingPreviewSource(id = 1)
            val second = CountingPreviewSource(id = 2, portrait = true)
            val small = PreviewRequest(first.ref, 32)
            val large = small.copy(sizePx = 96)
            val elsewhere = small.copy(ref = second.ref)

            openLoader(directory, first, second).use { loader ->
                loader.loadPreview(small).assertDimensions(width = 32, height = 16)
                loader.loadPreview(large).assertDimensions(width = 96, height = 48)
                loader.loadPreview(elsewhere).assertDimensions(width = 16, height = 32)
                assertEquals(2, first.generationCount)
                assertEquals(1, second.generationCount)

                val cachedSmall = loader.loadPreview(small)
                assertEquals(DataSource.DISK, cachedSmall.dataSource)
                cachedSmall.assertDimensions(width = 32, height = 16)
                assertEquals(2, first.generationCount)

                first.revision = "r2"
                first.portrait = true
                loader.loadPreview(small.copy(ref = first.ref)).assertDimensions(width = 16, height = 32)
                assertEquals(3, first.generationCount)
            }

            openLoader(directory, first, second).use { loader ->
                val revised = loader.loadPreview(small.copy(ref = first.ref))
                assertEquals(DataSource.DISK, revised.dataSource)
                revised.assertDimensions(width = 16, height = 32)
                val otherSource = loader.loadPreview(elsewhere)
                assertEquals(DataSource.DISK, otherSource.dataSource)
                otherSource.assertDimensions(width = 16, height = 32)
                assertEquals(3, first.generationCount)
                assertEquals(1, second.generationCount)
            }
        }
    }

    @Test
    fun `revoked access denies a request even when its preview is already cached`() = runTest {
        withCacheDirectory { directory ->
            val source = CountingPreviewSource(id = 1)
            val request = PreviewRequest(source.ref, 32)

            openLoader(directory, source).use { loader ->
                loader.loadPreview(request)
                assertEquals(DataSource.DISK, loader.loadPreview(request).dataSource)

                source.accessGranted = false
                loader.execute(request).assertPermissionDenied()
                assertEquals(1, source.generationCount)
            }

            openLoader(directory, source).use { loader ->
                loader.execute(request).assertPermissionDenied()
                assertEquals(1, source.generationCount)

                source.accessGranted = true
                val restored = loader.loadPreview(request)
                assertEquals(DataSource.DISK, restored.dataSource)
                restored.assertDimensions(width = 32, height = 16)
                assertEquals(1, source.generationCount)
            }
        }
    }

    @Test
    fun `memory hit validates access before returning a cached preview`() = runTest {
        withCacheDirectory { directory ->
            val source = CountingPreviewSource(id = 1)
            val request = ImageRequest.Builder(PlatformContext.INSTANCE)
                .data(PreviewRequest(source.ref, 32))
                .build()

            openLoader(directory, source).use { loader ->
                assertIs<SuccessResult>(loader.imageLoader.execute(request))
                val cached = assertIs<SuccessResult>(loader.imageLoader.execute(request))
                assertEquals(DataSource.MEMORY_CACHE, cached.dataSource)
                cached.assertDimensions(width = 32, height = 16)
                assertEquals(1, source.generationCount)

                source.accessGranted = false
                loader.imageLoader.execute(request).assertPermissionDenied()
                assertEquals(1, source.generationCount)
            }
        }
    }

    private suspend fun withCacheDirectory(test: suspend (Path) -> Unit) {
        val directory = Files.createTempDirectory("pixroost-preview-cache-").toFile()
        try {
            test(directory.toPath().toOkioPath())
        } finally {
            check(directory.deleteRecursively()) { "Could not remove the test cache directory" }
        }
    }

    private fun openLoader(directory: Path, vararg sources: CountingPreviewSource): PreviewImageLoader {
        val sourcesById = sources.associateBy { it.id }
        return PreviewImageLoader(
            context = PlatformContext.INSTANCE,
            cacheDirectory = directory,
            resolver = PreviewSourceResolver { sourcesById[it] },
            ioDispatcher = Dispatchers.IO,
        )
    }

    private suspend fun PreviewImageLoader.execute(request: PreviewRequest): ImageResult = imageLoader.execute(
        ImageRequest.Builder(PlatformContext.INSTANCE)
            .data(request)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build(),
    )

    private suspend fun PreviewImageLoader.loadPreview(request: PreviewRequest): SuccessResult {
        val result = execute(request)
        return assertIs<SuccessResult>(result, (result as? ErrorResult)?.throwable?.stackTraceToString())
    }

    private fun SuccessResult.assertDimensions(width: Int, height: Int) {
        assertEquals(width, image.width)
        assertEquals(height, image.height)
    }

    private fun ImageResult.assertPermissionDenied() {
        val failure = assertIs<ErrorResult>(this)
        val error = assertIs<PreviewLoadException>(failure.throwable)
        assertIs<PermissionDeniedError>(error.error)
    }

    private class CountingPreviewSource(override val id: Long, var portrait: Boolean = false) : PreviewSource {
        override val kind = SourceKind.LOCAL_FOLDER
        override val capabilities = setOf(Capability.READ, Capability.THUMBNAILS)
        var revision = "r1"
        var accessGranted = true
        var aspectRatio = 2
        var afterGeneration: () -> Unit = {}
        var generationCount = 0
            private set

        val ref: RemoteRef get() = RemoteRef(id, "image.png", revision)

        override suspend fun validatePreview(ref: RemoteRef): AppResult<RemoteRef> {
            val current = this.ref
            return when {
                !accessGranted -> AppResult.Failure(PermissionDeniedError())
                ref == current || ref == current.copy(revision = null) -> AppResult.Success(current)
                else -> AppResult.Failure(NotFoundError())
            }
        }

        override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): AppResult<ByteArray> {
            generationCount++
            val shortSide = (sizePx / aspectRatio).coerceAtLeast(1)
            val width = if (portrait) shortSide else sizePx
            val height = if (portrait) sizePx else shortSide
            val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
            val output = ByteArrayOutputStream()
            check(ImageIO.write(image, "png", output)) { "PNG encoder is unavailable" }
            afterGeneration()
            return AppResult.Success(output.toByteArray())
        }

        override fun changes(cursor: SyncCursor?): Nothing = error("The loader must not scan the source")

        override suspend fun quota(): Nothing = error("The loader must not check quota")

        override suspend fun open(ref: RemoteRef): Nothing = error("The loader must request a thumbnail")
    }
}
