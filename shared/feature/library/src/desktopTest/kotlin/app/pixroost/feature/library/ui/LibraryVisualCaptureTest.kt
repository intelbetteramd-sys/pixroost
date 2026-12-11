package app.pixroost.feature.library.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.sources.previews.data.PreviewImageLoader
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import coil3.PlatformContext
import kotlinx.coroutines.Dispatchers
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LibraryVisualCaptureTest {
    @Test
    fun phoneLight() = capture("library-phone-light", PixroostFormFactor.Mobile, dark = false)

    @Test
    fun phoneDark() = capture("library-phone-dark", PixroostFormFactor.Mobile, dark = true)

    @Test
    fun desktopLight() = capture("library-desktop-light", PixroostFormFactor.Desktop, dark = false)

    @Test
    fun desktopDark() = capture("library-desktop-dark", PixroostFormFactor.Desktop, dark = true)

    @Test
    fun phoneLargeTextEnglish() = capture(
        "library-phone-light-en-200",
        PixroostFormFactor.Mobile,
        dark = false,
        fontScale = LibraryVisualConstants.FONT_SCALE_LARGE,
        locale = Locale.ENGLISH,
    )

    @Test
    fun desktopVideosWithUnknownDate() = capture(
        "library-desktop-light-videos",
        PixroostFormFactor.Desktop,
        dark = false,
        filter = LibraryFilter.Videos,
    )

    private fun capture(
        name: String,
        formFactor: PixroostFormFactor,
        dark: Boolean,
        fontScale: Float = LibraryVisualConstants.FONT_SCALE_NORMAL,
        locale: Locale = Locale.forLanguageTag("ru-RU"),
        filter: LibraryFilter = LibraryFilter.All,
    ) {
        val mobile = formFactor == PixroostFormFactor.Mobile
        val width = if (mobile) LibraryVisualConstants.PHONE_WIDTH else LibraryVisualConstants.DESKTOP_WIDTH
        val height = if (mobile) LibraryVisualConstants.PHONE_HEIGHT else LibraryVisualConstants.DESKTOP_HEIGHT
        val state = LibraryVisualFixtures.state(filter)
        val sources = state.sources.associate { summary ->
            summary.sourceId to LibraryVisualPreviewSource(
                summary.sourceId,
                summary.kind,
                LibraryVisualFixtures.photosByReference,
            )
        }
        val cacheDirectory = Files.createTempDirectory("pixroost-feed-screenshot-")
        val previousLocale = Locale.getDefault()
        Locale.setDefault(locale)
        try {
            PreviewImageLoader(
                context = PlatformContext.INSTANCE,
                cacheDirectory = cacheDirectory.toOkioPath(),
                resolver = PreviewSourceResolver { sources[it] },
                ioDispatcher = Dispatchers.IO,
            ).use { loader ->
                runDesktopComposeUiTest(width = width, height = height) {
                    setContent {
                        LibraryVisualContent(state, loader.imageLoader, formFactor, dark, fontScale)
                    }
                    val count = if (locale == Locale.ENGLISH) "Photos and videos" else "Фото и видео"
                    onNodeWithText("$count · ${state.filteredCount}").assertIsDisplayed()
                    if (fontScale == LibraryVisualConstants.FONT_SCALE_LARGE) {
                        onNodeWithText("Connect gallery").assertIsDisplayed()
                        onNodeWithText("Refresh").assertIsDisplayed()
                    }
                    if (filter == LibraryFilter.Videos) onNodeWithText("Дата неизвестна").assertIsDisplayed()
                    val frame = captureLoadedFrame(sources.values)
                    assertEquals(width, frame.width)
                    assertEquals(height, frame.height)
                    LibraryVisualFrame.writePng(frame, name)
                }
            }
        } finally {
            Locale.setDefault(previousLocale)
            check(cacheDirectory.toFile().deleteRecursively()) { "Could not remove the test preview cache" }
        }
    }

    private fun DesktopComposeUiTest.captureLoadedFrame(sources: Collection<LibraryVisualPreviewSource>): ImageBitmap {
        val root = onNodeWithTag(LibraryVisualConstants.ROOT_TAG)
        val tileMatcher = SemanticsMatcher("fixture thumbnail") { node ->
            node.config.contains(SemanticsProperties.TestTag) &&
                node.config[SemanticsProperties.TestTag].startsWith(LibraryVisualConstants.TILE_TAG_PREFIX)
        }
        val visible = onAllNodes(tileMatcher, useUnmergedTree = true).fetchSemanticsNodes()
            .filter { node ->
                val bounds = node.boundsInRoot
                node.size.width > 0 && bounds.width >= node.size.width && bounds.height >= node.size.height
            }
        assertTrue(visible.isNotEmpty(), "Expected at least one fully visible thumbnail")
        val expectedIds = visible.map { node ->
            node.config[SemanticsProperties.TestTag].removePrefix(LibraryVisualConstants.TILE_TAG_PREFIX)
        }.toSet()
        waitUntil("fixture PNG bytes for all fully visible thumbnails", LibraryVisualConstants.PREVIEW_TIMEOUT_MILLIS) {
            val generatedIds = sources.flatMap { it.generated.map { ref -> ref.key } }.toSet()
            generatedIds.containsAll(expectedIds)
        }

        // Returning PNG bytes precedes Coil decode and Compose drawing. Wait for actual pixels as well.
        val tileBounds = visible.map { it.boundsInRoot }
        var rendered: ImageBitmap? = null
        waitUntil("decoded thumbnails in the captured frame", LibraryVisualConstants.PREVIEW_TIMEOUT_MILLIS) {
            val frame = root.captureToImage()
            LibraryVisualFrame.hasPictureInEveryTile(frame, tileBounds).also { ready ->
                if (ready) rendered = frame
            }
        }
        return checkNotNull(rendered)
    }
}
