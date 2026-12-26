package app.pixroost.feature.library.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.pixroost.core.result.StorageError
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.sources.previews.data.PreviewImageLoader
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import coil3.PlatformContext
import kotlinx.coroutines.Dispatchers
import okio.Path.Companion.toOkioPath
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LibraryVisualCaptureTest {
    @Test
    fun fullApplicationMatrix() {
        (LibraryVisualCases.normal + LibraryVisualCases.states + LibraryVisualCases.videos).forEach(::capture)
    }

    @Test
    fun recovery() {
        LibraryVisualCases.normal.filter { it.width == 360 || it.width == 1280 }.forEach { case ->
            val failed = case.state.copy(error = StorageError())
            capture(
                case.copy(
                    name = "recovery-empty-${case.name}",
                    state = failed.copy(groups = emptyList(), timeline = emptyList(), totalCount = 0),
                    connectionError = StorageError(),
                ),
            )
            capture(
                case.copy(name = "recovery-loaded-${case.name}", state = failed, connectionError = StorageError()),
            )
        }
    }

    @Test
    fun displacedFeed() {
        LibraryVisualCases.normal.filter { it.width == 360 || it.width == 1280 }.forEach { case ->
            capture(case.copy(name = "latest-${case.name}", state = case.state.copy(canReturnToLatest = true)))
        }
    }

    private fun capture(case: LibraryVisualCase) = LibraryVisualCacheDirectory().use { cacheDirectory ->
        val sources = LibraryVisualFixtures.state(LibraryFilter.All).sources.associate { summary ->
            summary.sourceId to LibraryVisualPreviewSource(
                summary.sourceId,
                summary.kind,
                LibraryVisualFixtures.photosByReference,
            )
        }
        val previousLocale = Locale.getDefault()
        Locale.setDefault(case.locale)
        try {
            PreviewImageLoader(
                context = PlatformContext.INSTANCE,
                cacheDirectory = cacheDirectory.path.toOkioPath(),
                resolver = PreviewSourceResolver { sources[it] },
                ioDispatcher = Dispatchers.IO,
            ).use { loader ->
                runDesktopComposeUiTest(width = case.width, height = case.height) {
                    setContent {
                        LibraryVisualContent(
                            case.state, loader.imageLoader, case.formFactor, case.dark,
                            case.fontScale, case.limitedAccess, case.isSynchronizing,
                            case.connectionError, case.deniedAccess, case.startupFailure,
                        )
                    }
                    onNodeWithTag("nav-item-feed").assertIsDisplayed()
                    if (case.state.error != null && case.state.groups.isNotEmpty() && case.fontScale == 2f) {
                        onNodeWithTag("library-grid").performScrollToIndex(16)
                        onNodeWithTag("library-retry-read").assertIsDisplayed()
                    }
                    val frame = if (case.state.groups.any { it.items.isNotEmpty() }) {
                        captureLoadedFrame(sources.values)
                    } else {
                        waitForIdle()
                        onNodeWithTag(LibraryVisualConstants.ROOT_TAG).captureToImage()
                    }
                    assertEquals(case.width, frame.width, case.name)
                    assertEquals(case.height, frame.height, case.name)
                    LibraryVisualFrame.writePng(frame, case.name)
                }
            }
        } finally {
            Locale.setDefault(previousLocale)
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
