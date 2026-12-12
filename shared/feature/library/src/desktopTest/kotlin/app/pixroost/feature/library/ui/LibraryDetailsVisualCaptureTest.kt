package app.pixroost.feature.library.ui

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.pixroost.core.result.StorageError
import app.pixroost.feature.library.ui.model.LibraryDetailsState
import app.pixroost.sources.previews.data.PreviewImageLoader
import app.pixroost.sources.previews.domain.PreviewSourceResolver
import coil3.PlatformContext
import kotlinx.coroutines.Dispatchers
import okio.Path.Companion.toOkioPath
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LibraryDetailsVisualCaptureTest {
    @Test
    fun detailsMatrix() {
        LibraryVisualCases.normal.forEach { capture(it, LibraryDetailsVisualFixtures.state, "normal") }
        LibraryVisualCases.normal.filter { it.width == 412 && it.fontScale == 1f && it.locale.language == "ru" }
            .forEach { case ->
                val base = LibraryDetailsVisualFixtures.state
                capture(case, base.copy(details = null, loading = true), "loading")
                capture(case, base.copy(details = null, error = StorageError()), "error")
                val hidden = base.details!!.copy(
                    previewItem = null,
                    copies = base.details.copies.map {
                        it.copy(availability = app.pixroost.library.domain.model.LibraryCopyAvailability.Inaccessible)
                    },
                )
                capture(case, base.copy(details = hidden), "unavailable")
            }
    }

    private fun capture(case: LibraryVisualCase, details: LibraryDetailsState, kind: String) =
        LibraryVisualCacheDirectory().use { cache ->
            val sources = LibraryDetailsVisualFixtures.feed.sources.associate { source ->
                source.sourceId to
                    LibraryVisualPreviewSource(source.sourceId, source.kind, LibraryVisualFixtures.photosByReference)
            }
            val locale = Locale.getDefault()
            Locale.setDefault(case.locale)
            try {
                PreviewImageLoader(
                    PlatformContext.INSTANCE,
                    cache.path.toOkioPath(),
                    PreviewSourceResolver {
                        sources[it]
                    },
                    Dispatchers.IO,
                )
                    .use { loader ->
                        runDesktopComposeUiTest(width = case.width, height = case.height) {
                            setContent { LibraryDetailsVisualContent(case, details, loader.imageLoader) }
                            waitForIdle()
                            if (details.details?.previewItem != null) {
                                waitUntil("decoded inspector preview", LibraryVisualConstants.PREVIEW_TIMEOUT_MILLIS) {
                                    onAllNodes(
                                        androidx.compose.ui.test.hasTestTag("where-preview-ready"),
                                        useUnmergedTree = true,
                                    )
                                        .fetchSemanticsNodes().isNotEmpty()
                                }
                            }
                            val frame = onNodeWithTag(
                                LibraryVisualConstants.ROOT_TAG,
                                useUnmergedTree = true,
                            ).captureToImage()
                            assertEquals(case.width, frame.width)
                            assertEquals(case.height, frame.height)
                            val name = listOf(
                                "where",
                                case.width,
                                if (case.dark) "dark" else "light",
                                case.locale.language,
                                (case.fontScale * 100).toInt(),
                                kind,
                            ).joinToString("-")
                            LibraryVisualFrame.writePng(frame, name)
                            if (kind == "normal") captureCopies(case, name)
                        }
                    }
            } finally {
                Locale.setDefault(locale)
            }
        }

    private fun DesktopComposeUiTest.captureCopies(case: LibraryVisualCase, name: String) {
        if (case.width !in listOf(360, 1280) || case.fontScale != 1f || case.locale.language != "ru") return
        onNodeWithTag("where-copy-1", useUnmergedTree = true).performScrollTo()
        waitForIdle()
        LibraryVisualFrame.writePng(
            onNodeWithTag(LibraryVisualConstants.ROOT_TAG, useUnmergedTree = true).captureToImage(),
            "$name-copies",
        )
    }
}
