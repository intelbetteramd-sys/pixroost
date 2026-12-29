package app.pixroost.feature.library.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import app.pixroost.feature.library.ui.model.LibraryVideoState
import app.pixroost.sources.api.domain.model.SourceKind
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Synthetic Compose evidence for desktop layout; native playback and visual approval are separate. */
@OptIn(ExperimentalTestApi::class)
class DesktopVideoVisualTest {
    private val cases = buildList {
        for ((width, height) in listOf(1280 to 820, 680 to 560)) {
            for (dark in listOf(false, true)) {
                for (locale in listOf(Locale.forLanguageTag("ru-RU"), Locale.ENGLISH)) {
                    for (scale in listOf(1f, 2f)) {
                        add(
                            LibraryVisualCase(
                                "desktop-video",
                                width,
                                height,
                                PixroostFormFactor.Desktop,
                                dark,
                                scale,
                                locale,
                            ),
                        )
                    }
                }
            }
        }
    }
    private val ready = LibraryVideoState(
        selectedItem = LibraryVisualCases.videos.state.groups.first().items.first().copy(takenAt = null),
        fileName = "Clip.mp4",
        durationMs = 222_000,
        seekable = true,
        aspectRatio = 16f / 9f,
    )
    private val syntheticFrame: DrawScope.() -> Unit = {
        // Deliberately synthetic: visible edges and shapes expose fitting or clipping.
        drawRect(Color(0xFF163947))
        drawRect(
            Color(0xFF4F9B9A),
            topLeft = Offset(0f, size.height * .55f),
            size = Size(size.width, size.height * .45f),
        )
        drawCircle(
            Color(0xFFF4CB76),
            radius = size.minDimension * .12f,
            center = Offset(size.width * .7f, size.height * .3f),
        )
        drawLine(Color.White, Offset.Zero, Offset(size.width, size.height), 2f)
    }

    @Test
    fun `desktop matrix keeps titles video and play usable`() {
        // Balance the two title and aspect variants across the full viewport/theme/locale/scale matrix.
        for (case in cases) {
            val long = case.dark.xor(case.locale.language == "ru").xor(case.fontScale == 2f)
            val state = ready.copy(
                selectedItem = ready.selectedItem?.copy(
                    takenAt = if (long) Instant.parse("2026-06-15T12:30:00Z") else null,
                ),
                fileName = if (long) {
                    "Holiday by the sea with family and friends - an afternoon walk along the waterfront " +
                        "and a beautiful sunset remembered together.mp4"
                } else {
                    "Clip.mp4"
                },
                aspectRatio = if (long) 9f / 16f else 16f / 9f,
            )
            capture(case, state, if (long) "long-dated-portrait" else "short-undated-landscape")
        }
    }

    @Test
    fun `desktop errors at large text have no play or mobile permission actions`() {
        val failures = listOf(
            LibraryVideoFailure.MISSING,
            LibraryVideoFailure.UNSUPPORTED,
            LibraryVideoFailure.PLAYBACK,
        )
        for (case in cases.filter { it.width == 680 && it.fontScale == 2f }) {
            // These are the failures emitted by DesktopVideoController; ACCESS/METADATA are Android-only.
            capture(case.copy(width = 360, height = 720), ready.copy(loading = true), "loading")
            for (failure in failures) {
                capture(case, ready.copy(failure = failure), failure.name.lowercase(Locale.ROOT))
            }
        }
    }

    @Test
    fun distributionExplainsUnavailablePlaybackInInspector() {
        val item = checkNotNull(ready.selectedItem)
        val base = checkNotNull(LibraryDetailsVisualFixtures.state.details)
        val copy = base.copies.first().copy(
            sourceKind = SourceKind.LOCAL_FOLDER,
            sourceTitle = "Pictures",
            fileName = "Clip.mp4",
            mimeType = "video/mp4",
        )
        val details = LibraryDetailsVisualFixtures.state.copy(
            selectedItem = item,
            details = base.copy(
                assetId = item.assetId,
                type = item.type,
                takenAt = null,
                width = null,
                height = null,
                previewItem = item,
                copies = listOf(copy),
            ),
        )
        val previous = Locale.getDefault()
        try {
            for (case in cases.filter { it.width == 1280 }) {
                Locale.setDefault(case.locale)
                runDesktopComposeUiTest(width = case.width, height = case.height) {
                    setContent {
                        CompositionLocalProvider(LocalDensity provides Density(1f, case.fontScale)) {
                            PixroostTheme(darkTheme = case.dark, formFactor = PixroostFormFactor.Desktop) {
                                LibraryDetailsLayout(
                                    details,
                                    {},
                                    {},
                                    {},
                                    { _, _ -> error("Video preview is unavailable") },
                                    videoPlaybackUnavailable = true,
                                ) { _, _ -> }
                            }
                        }
                    }
                    val notice = onNodeWithTag("library-video-unavailable")
                    notice.assertIsDisplayed().checkFullyVisible()
                    onNodeWithTag("library-video-toggle").assertDoesNotExist()
                    val text = notice.textLayout()
                    assertEquals(text.layoutInput.text.length, text.getLineEnd(text.lineCount - 1))
                    val frame = onNodeWithTag("where-details-panel").captureToImage()
                    val theme = if (case.dark) "dark" else "light"
                    val name = "unavailable-$theme-${case.locale.language}-${(case.fontScale * 100).toInt()}"
                    LibraryVisualFrame.writePng(frame, name, "build/reports/desktop-video-screenshots")
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun capture(case: LibraryVisualCase, state: LibraryVideoState, kind: String) {
        val previous = Locale.getDefault()
        Locale.setDefault(case.locale)
        try {
            runDesktopComposeUiTest(width = case.width, height = case.height) {
                val actions = mutableListOf<String>()
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f, case.fontScale)) {
                        PixroostTheme(darkTheme = case.dark, formFactor = PixroostFormFactor.Desktop) {
                            LibraryVideoLayout(
                                state = state,
                                onClose = { actions.add("close") },
                                onWhere = { actions.add("where") },
                                onToggle = { actions.add("play") },
                                onSeek = { actions.add("seek") },
                                onRetry = { actions.add("retry") },
                                video = { modifier ->
                                    if (!state.loading) {
                                        Canvas(modifier.testTag("desktop-video-surface"), onDraw = syntheticFrame)
                                    }
                                },
                                modifier = Modifier.testTag(LibraryVisualConstants.ROOT_TAG),
                            ) {}
                        }
                    }
                }
                val name = listOf(
                    "desktop-video",
                    "${case.width}x${case.height}",
                    if (case.dark) "dark" else "light",
                    case.locale.language,
                    (case.fontScale * 100).toInt(),
                    kind,
                ).joinToString("-")
                saveFrame(case, name)
                checkHeader(state)
                if (state.loading) {
                    onNodeWithTag("library-video-slider").assertIsNotEnabled()
                    onNodeWithTag("library-video-toggle").assertIsNotEnabled()
                } else if (state.failure == null) {
                    checkPlayback(case, state, name, actions)
                } else {
                    checkFailure(state.failure, actions)
                }
                checkReadableText(state.fileName)
                onNodeWithTag("library-video-where").performScrollTo().checkButton().performMouseInput { click() }
                onNodeWithTag("library-video-close").performScrollTo().checkButton().performMouseInput { click() }
                assertEquals(listOf("where", "close"), runOnIdle { actions.takeLast(2) }, name)
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun DesktopComposeUiTest.saveFrame(case: LibraryVisualCase, name: String) {
        val frame = onNodeWithTag(LibraryVisualConstants.ROOT_TAG).captureToImage()
        assertEquals(case.width, frame.width, name)
        assertEquals(case.height, frame.height, name)
        LibraryVisualFrame.writePng(frame, name, "build/reports/desktop-video-screenshots")
    }

    private fun DesktopComposeUiTest.checkHeader(state: LibraryVideoState) {
        val title = onNodeWithText(checkNotNull(state.fileName), useUnmergedTree = true)
        title.assertIsDisplayed().checkFullyVisible()
        val layout = title.textLayout()
        val long = state.selectedItem?.takenAt != null
        assertEquals(if (long) 2 else 1, layout.lineCount)
        assertFalse(layout.isLineEllipsized(0), "The first title line must remain readable")
        val close = onNodeWithTag("library-video-close").checkButton().fetchSemanticsNode().boundsInRoot
        val text = title.fetchSemanticsNode().boundsInRoot
        val firstLineCenter = text.top + (layout.getLineTop(0) + layout.getLineBottom(0)) / 2
        assertEquals(firstLineCenter, close.center.y, 1f, "Close must align with the first title line")
        val where = onNodeWithTag("library-video-where").checkButton().fetchSemanticsNode().boundsInRoot
        assertEquals(24f, text.top.coerceAtMost(close.top), 1f, "Match photo header inset")
        assertEquals(24f, close.left, 1f, "Match photo close button inset")
        assertFalse(close.overlaps(text), "Close overlaps the title")
        assertFalse(where.overlaps(text), "Where overlaps the title")
        assertFalse(where.overlaps(close), "Header button targets overlap")
        val dates = onAllNodes(hasText(" · ", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(if (long) 1 else 0, dates.size, "Date must follow the selected item")
        if (long) assertTrue(dates.single().boundsInRoot.top >= text.bottom, "Date overlaps the title")
    }

    private fun DesktopComposeUiTest.checkPlayback(
        case: LibraryVisualCase,
        state: LibraryVideoState,
        name: String,
        actions: MutableList<String>,
    ) {
        val surface = onNodeWithTag("desktop-video-surface").assertIsDisplayed()
        surface.checkFullyVisible()
        val bounds = surface.fetchSemanticsNode().boundsInRoot
        assertEquals(checkNotNull(state.aspectRatio), bounds.width / bounds.height, .02f, name)
        assertTrue(
            LibraryVisualFrame.hasPictureInEveryTile(
                onNodeWithTag(LibraryVisualConstants.ROOT_TAG).captureToImage(),
                listOf(bounds),
            ),
            "The synthetic video frame must contain visible picture detail",
        )
        val play = onNodeWithTag("library-video-toggle").checkButton()
        val playBounds = play.fetchSemanticsNode().boundsInRoot
        assertFalse(bounds.overlaps(playBounds), "Video overlaps Play")
        assertTrue(bounds.bottom <= playBounds.top, "Play must remain below the video")
        val start = onNodeWithText("00:00").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val end = onNodeWithText("03:42").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val slider = onNodeWithTag("library-video-slider").assertIsEnabled().assertIsDisplayed()
        slider.checkFullyVisible()
        val track = slider.fetchSemanticsNode().boundsInRoot
        assertTrue(track.width >= 160f, "Seek track must remain usable")
        assertFalse(track.overlaps(start) || track.overlaps(end), "Seek track overlaps timestamps")
        assertFalse(track.overlaps(playBounds), "Seek track overlaps Play")
        onNodeWithText(if (case.locale.language == "ru") "Воспроизвести" else "Play").assertIsDisplayed()
        assertTrue(runOnIdle { actions.isEmpty() }, "Rendering must not dispatch actions")
        play.performMouseInput { click() }
        assertEquals(listOf("play"), runOnIdle { actions.toList() }, name)
        // Also expose the control area explicitly for the designer's large-text review.
        if (case.fontScale == 2f) {
            play.performScrollTo()
            saveFrame(case, "$name-controls")
        }
    }

    private fun DesktopComposeUiTest.checkFailure(failure: LibraryVideoFailure, actions: MutableList<String>) {
        val russian = Locale.getDefault().language == "ru"
        val message = when (failure) {
            LibraryVideoFailure.MISSING -> if (russian) {
                "Видео недоступно. Проверьте подключение папки и права на чтение."
            } else {
                "Video unavailable. Check the folder connection and read permissions."
            }

            LibraryVideoFailure.UNSUPPORTED -> if (russian) {
                "Устройство не поддерживает формат этого видео."
            } else {
                "This device doesn’t support the video format."
            }

            LibraryVideoFailure.PLAYBACK -> if (russian) {
                "Не удалось воспроизвести видео. Попробуйте ещё раз."
            } else {
                "Couldn’t play the video. Try again."
            }

            else -> error("Not a desktop failure: $failure")
        }
        onNodeWithText(message).assertIsDisplayed().checkFullyVisible()
        onNodeWithTag("desktop-video-surface").assertDoesNotExist()
        onNodeWithTag("library-video-toggle").assertDoesNotExist()
        onNodeWithTag("library-video-slider").assertDoesNotExist()
        for (label in listOf("Play", "Воспроизвести", "Open settings", "Открыть настройки")) {
            onNodeWithText(label).assertDoesNotExist()
        }
        for (label in listOf("Allow original metadata", "Разрешить метаданные оригинала")) {
            onNodeWithText(label).assertDoesNotExist()
        }
        assertTrue(runOnIdle { actions.isEmpty() }, "An error must not trigger playback or permission requests")
        val retry = onNodeWithTag("library-video-retry")
        assertEquals(
            if (failure == LibraryVideoFailure.UNSUPPORTED) 2 else 3,
            onAllNodes(hasClickAction()).fetchSemanticsNodes().size,
            "Only Close, Where and a meaningful retry may be offered on desktop",
        )
        when (failure) {
            LibraryVideoFailure.MISSING, LibraryVideoFailure.PLAYBACK -> {
                onNodeWithText(if (russian) "Повторить" else "Try again").assertIsDisplayed()
                retry.checkButton().performMouseInput { click() }
                assertEquals(listOf("retry"), runOnIdle { actions.toList() })
            }

            else -> retry.assertDoesNotExist()
        }
    }

    private fun DesktopComposeUiTest.checkReadableText(fileName: String?) {
        val texts = onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        )
        for (index in texts.fetchSemanticsNodes().indices) {
            val text = texts[index].performScrollTo().assertIsDisplayed()
            text.checkFullyVisible()
            val layout = text.textLayout()
            // A long filename may end in an intentional ellipsis; action and error labels may not.
            if (layout.layoutInput.text.text != fileName) {
                // Desktop paragraph bounds are fractional, while the measured node rounds to pixels.
                val last = layout.lineCount - 1
                assertTrue(layout.getLineBottom(last) <= layout.size.height + 1f)
                assertEquals(layout.layoutInput.text.length, layout.getLineEnd(last))
                for (line in 0..last) assertFalse(layout.isLineEllipsized(line))
            }
        }
    }

    private fun SemanticsNodeInteraction.checkButton(): SemanticsNodeInteraction {
        assertIsDisplayed().assertIsEnabled()
        checkFullyVisible()
        val bounds = fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.width >= 32f && bounds.height >= 32f, "Desktop target smaller than 32 dp: $bounds")
        return this
    }

    private fun SemanticsNodeInteraction.checkFullyVisible() {
        val node = fetchSemanticsNode()
        val visible = node.boundsInRoot
        assertEquals(node.size.width.toFloat(), visible.width, 1f, "Horizontally clipped: $visible")
        assertEquals(node.size.height.toFloat(), visible.height, 1f, "Vertically clipped: $visible")
        assertTrue(visible.width > 0 && visible.height > 0, "Empty visible bounds: $visible")
    }
}

private fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    return layouts.single()
}
