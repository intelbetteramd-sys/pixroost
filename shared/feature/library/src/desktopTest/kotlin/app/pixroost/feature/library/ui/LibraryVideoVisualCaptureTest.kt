package app.pixroost.feature.library.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import app.pixroost.feature.library.ui.model.LibraryVideoState
import org.jetbrains.skia.Image
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LibraryVideoVisualCaptureTest {
    private val picture = checkNotNull(javaClass.getResourceAsStream("/photos/ph-sea.png")).use { stream ->
        Image.makeFromEncoded(stream.readBytes()).use { it.toComposeImageBitmap() }
    }
    private val paused = LibraryVideoState(
        selectedItem = LibraryVisualCases.videos.state.groups.first().items.first(),
        fileName = "VID_2041.mp4",
        positionMs = 12_000,
        durationMs = 222_000,
        seekable = true,
        aspectRatio = picture.width.toFloat() / picture.height,
    )

    @Test
    fun videoMatrix() {
        for (case in LibraryVisualCases.normal.filter { it.width == 360 || it.width == 840 }) {
            capture(case, paused, "paused")
            if (case.width == 360) {
                val undated = paused.copy(
                    selectedItem = paused.selectedItem?.copy(takenAt = null),
                    fileName = "ColorMotion.mp4",
                )
                capture(case, undated, "undated")
            }
            if (case.width == 360) {
                val landscape = case.copy(width = 740, height = 360)
                capture(landscape, paused.copy(playing = true), "playing")
                if (case.fontScale == 2f) {
                    val long = paused.copy(fileName = "Holiday_".repeat(20) + ".mp4", durationMs = 5_025_000)
                    capture(case, long, "long")
                }
            }
        }
    }

    @Test
    fun playbackStatesAndErrors() {
        for (case in LibraryVisualCases.normal.filter { it.width == 360 && it.fontScale == 2f }) {
            capture(case, LibraryVideoState(paused.selectedItem, loading = true), "loading")
            capture(case, paused.copy(positionMs = 0, durationMs = null, seekable = false), "unknown")
            capture(case, paused.copy(ended = true, positionMs = 222_000), "ended")
            for (failure in LibraryVideoFailure.entries) {
                capture(case, paused.copy(failure = failure), failure.name.lowercase())
            }
        }
    }

    private fun capture(case: LibraryVisualCase, state: LibraryVideoState, kind: String) {
        val previous = Locale.getDefault()
        Locale.setDefault(case.locale)
        try {
            runDesktopComposeUiTest(width = case.width, height = case.height) {
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f, case.fontScale)) {
                        PixroostTheme(case.dark, case.formFactor) {
                            LibraryVideoLayout(
                                state,
                                {},
                                {},
                                {},
                                {},
                                {},
                                video = { androidx.compose.foundation.Image(picture, null, it) },
                                modifier = Modifier.testTag(LibraryVisualConstants.ROOT_TAG),
                            ) {}
                        }
                    }
                }
                val name = listOf(
                    "video",
                    "${case.width}x${case.height}",
                    if (case.dark) "dark" else "light",
                    case.locale.language,
                    (case.fontScale * 100).toInt(),
                    kind,
                ).joinToString("-")
                val root = onNodeWithTag(LibraryVisualConstants.ROOT_TAG, useUnmergedTree = true)
                val frame = root.captureToImage()
                assertEquals(case.width, frame.width)
                assertEquals(case.height, frame.height)
                val directory = "build/reports/video-screenshots"
                LibraryVisualFrame.writePng(frame, name, directory)
                if (case.height == 360 && case.fontScale == 2f) {
                    val control = onNodeWithTag("library-video-toggle").fetchSemanticsNode()
                    assertEquals(control.size.height.toFloat(), control.boundsInRoot.height, 1f, name)
                    onNodeWithTag("library-video-toggle").performScrollTo()
                    LibraryVisualFrame.writePng(root.captureToImage(), "$name-controls", directory)
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }
}
