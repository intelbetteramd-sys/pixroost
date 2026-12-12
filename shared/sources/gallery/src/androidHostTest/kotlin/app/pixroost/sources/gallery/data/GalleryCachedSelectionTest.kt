package app.pixroost.sources.gallery.data

import android.Manifest
import android.app.Application
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.sources.previews.data.PreviewImageLoader
import app.pixroost.sources.previews.domain.PreviewLoadException
import app.pixroost.sources.previews.domain.PreviewRequest
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import coil3.decode.DataSource
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toOkioPath
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryCachedSelectionTest {
    @Test
    fun `a warmed Android preview is rejected when only that photo loses selected access`() = runTest {
        val app: Application = RuntimeEnvironment.getApplication()
        shadowOf(app).denyPermissions(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        val gateway = SelectedGalleryGateway(app)
        val source = GalleryMediaSource(7, gateway, DefaultDispatcherProvider)
        val directory = Files.createTempDirectory(app.cacheDir.toPath(), "pixroost-selected-cache-").toFile()
        try {
            PreviewImageLoader(
                app,
                directory.toOkioPath(),
                PreviewSourceResolver { id ->
                    source.takeIf { it.id == id }
                },
                Dispatchers.IO,
            )
                .use { loader ->
                    val request = ImageRequest.Builder(app).data(PreviewRequest(gateway.first, 32)).size(32).build()
                    val shown = assertIs<SuccessResult>(loader.imageLoader.execute(request))
                    assertEquals(32, shown.image.width)
                    assertEquals(
                        DataSource.MEMORY_CACHE,
                        assertIs<SuccessResult>(loader.imageLoader.execute(request)).dataSource,
                    )
                    gateway.selected = setOf(gateway.second.key)
                    assertTrue(MediaStoreAccess.current(app).canRead)
                    assertTrue(MediaStoreAccess.current(app).selected)
                    assertIs<AppResult.Success<*>>(source.validatePreview(gateway.second))
                    val blocked = assertIs<ErrorResult>(loader.imageLoader.execute(request))
                    assertIs<NotFoundError>(assertIs<PreviewLoadException>(blocked.throwable).error)
                    assertEquals(1, gateway.thumbnailRequests)
                    assertEquals(0, gateway.originalRequests)
                }
        } finally {
            check(checkNotNull(directory.parentFile).canonicalFile == app.cacheDir.canonicalFile)
            check(directory.deleteRecursively())
        }
    }
}
