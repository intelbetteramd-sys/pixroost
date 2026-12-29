package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import app.pixroost.feature.library.ui.model.LibraryVideoState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LibraryVideoLayoutTest {
    private val feed = LibraryVisualCases.videos.state
    private val item = feed.groups.first().items.first()
    private val ready = LibraryVideoState(item, "VID_2041.mp4", durationMs = 222_000, seekable = true, aspectRatio = 2f)

    @Test
    fun escapeRespectsDetailsAndRestoresFocusToTheLiveFeed() = runDesktopComposeUiTest(width = 840, height = 720) {
        var state by mutableStateOf(LibraryVideoState())
        var details by mutableStateOf(false)
        setContent {
            PixroostTheme {
                LibraryVideoLayout(
                    state,
                    { state = LibraryVideoState() },
                    { details = true },
                    {},
                    {},
                    {},
                    { Box(it.testTag("frame")) },
                    detailsOpen = details,
                ) {
                    LibraryScreen(
                        feed,
                        {},
                        {},
                        {},
                        {},
                        thumbnail = { _, modifier -> Box(modifier) },
                        onOpen = { state = ready.copy(selectedItem = it) },
                        selectedAssetId = state.selectedItem?.assetId,
                    )
                }
            }
        }
        val tile = onNodeWithTag("library-tile-${item.assetId}")
        val close = onNodeWithTag("library-video-close")
        val where = onNodeWithTag("library-video-where")
        tile.performClick()
        tile.assertDoesNotExist()
        close.assertIsFocused()
        where.performClick()
        assertTrue(runOnIdle { details })
        where.performKeyInput { pressKey(Key.Escape) }
        close.assertExists()
        runOnIdle { details = false }
        where.assertIsFocused().performKeyInput { pressKey(Key.Escape) }
        tile.assertIsFocused().performClick()
        close.performClick()
        onNodeWithTag("frame").assertDoesNotExist()
        tile.assertIsFocused()
    }

    @Test
    fun scrubCommitsOnlyOnReleaseDuringPlayback() = runDesktopComposeUiTest(width = 840, height = 700) {
        var state by mutableStateOf(ready.copy(positionMs = 12_000))
        val seeks = mutableListOf<Long>()
        setContent {
            PixroostTheme {
                LibraryVideoLayout(
                    state,
                    {},
                    {},
                    { state = state.copy(playing = !state.playing) },
                    { seeks.add(it) },
                    {},
                    { Box(it.testTag("frame")) },
                ) {}
            }
        }
        val frame = onNodeWithTag("frame").fetchSemanticsNode().boundsInRoot
        assertEquals(2f, frame.width / frame.height, 0.01f)
        val start = onNodeWithText("00:12").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val end = onNodeWithText("03:42").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(end.right - start.left <= 640f)
        val toggle = onNodeWithTag("library-video-toggle")
        toggle.performClick()
        assertTrue(runOnIdle { state.playing })
        val bar = onNodeWithTag("library-video-slider")
        val track = bar.fetchSemanticsNode().boundsInRoot
        assertTrue(
            track.width >= 160f && track.left >= start.right && track.right <= end.left,
            "Overlapping controls: $start, $track, $end",
        )
        val description = SemanticsProperties.StateDescription
        assertTrue(bar.fetchSemanticsNode().config[description].contains("00:12"))
        bar.performTouchInput {
            // The semantics node includes extra horizontal hit slop outside the visual track.
            down(center.copy(x = width * .1f))
            moveTo(center.copy(x = width * .3f))
            moveTo(center)
        }
        runOnIdle { state = state.copy(positionMs = 13_000) }
        val preview = bar.fetchSemanticsNode().config[description]
        assertTrue(!preview.contains("00:12") && !preview.contains("00:13"), preview)
        assertTrue(seeks.isEmpty())
        bar.performTouchInput { up() }
        assertTrue(runOnIdle { seeks.single() in 90_000L..130_000L })
        bar.performSemanticsAction(SemanticsActions.SetProgress) { it(.75f) }
        assertEquals(166_500L, runOnIdle { seeks.last() })
        toggle.performClick()
        assertTrue(runOnIdle { !state.playing })
    }

    @Test
    fun loadingAndFailureActions() = runDesktopComposeUiTest(width = 360, height = 720) {
        var state by mutableStateOf(LibraryVideoState(item, loading = true))
        var retries = 0
        setContent {
            PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                LibraryVideoLayout(state, {}, {}, {}, {}, { retries++ }, { Box(it.testTag("frame")) }) {}
            }
        }
        onNodeWithTag("frame").assertExists()
        onNodeWithText("--:--").assertIsDisplayed()
        onNodeWithTag("library-video-toggle").assertIsNotEnabled()
        onNodeWithTag("library-video-slider").assertIsNotEnabled()
        for (failure in LibraryVideoFailure.entries) {
            runOnIdle { state = ready.copy(failure = failure) }
            onNodeWithTag("frame").assertDoesNotExist()
            onNodeWithTag("library-video-toggle").assertDoesNotExist()
            onNodeWithTag("library-video-where").assertIsDisplayed()
            val retry = onNodeWithTag("library-video-retry")
            when (failure) {
                LibraryVideoFailure.MISSING, LibraryVideoFailure.UNSUPPORTED -> retry.assertDoesNotExist()
                else -> retry.performClick()
            }
        }
        assertEquals(3, retries)
    }

    @Test
    fun largeTextAndLongNamesLeaveActionsReachable() = runDesktopComposeUiTest(width = 360, height = 320) {
        val name = "holiday".repeat(32) + ".mp4"
        val state = ready.copy(fileName = name, durationMs = 5_025_000, positionMs = 12_000)
        var plays = 0
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                PixroostTheme {
                    LibraryVideoLayout(state, {}, {}, { plays++ }, {}, {}, { Box(it) }) {}
                }
            }
        }
        onNodeWithText(name).assertExists()
        onNodeWithTag("library-video-where").performScrollTo().assertIsDisplayed()
        onNodeWithText("1:23:45").performScrollTo().assertIsDisplayed()
        onNodeWithTag("library-video-slider").performScrollTo().assertIsDisplayed()
        onNodeWithTag("library-video-toggle").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, plays)
        onNodeWithTag("library-video-close").performScrollTo().assertIsDisplayed()
    }
}
