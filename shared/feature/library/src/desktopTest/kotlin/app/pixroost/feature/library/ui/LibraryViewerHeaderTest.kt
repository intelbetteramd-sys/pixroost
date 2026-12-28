package app.pixroost.feature.library.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.ui.component.LibraryPhotoHeader
import app.pixroost.feature.library.ui.component.LibraryVideoHeader
import app.pixroost.feature.library.ui.model.LibraryVideoState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class LibraryViewerHeaderTest {
    @Test
    fun videoCloseTracksFirstLineWithOrWithoutDate() {
        for (dated in listOf(false, true)) {
            checkAlignment("ColorMotion.mp4", video = true, dated = dated)
            for (scale in listOf(1f, 2f)) {
                checkAlignment("Long video filename ".repeat(3), video = true, dated = dated, scale = scale)
            }
        }
    }

    @Test
    fun photoCloseTracksFirstLineOnPhoneAndDesktop() {
        for (form in PixroostFormFactor.entries) {
            checkAlignment("IMG_2041.jpg", video = false, form = form)
            for (scale in listOf(1f, 2f)) {
                checkAlignment("Long photo filename ".repeat(6), video = false, form = form, scale = scale)
            }
        }
    }

    private fun checkAlignment(
        name: String,
        video: Boolean,
        form: PixroostFormFactor = PixroostFormFactor.Mobile,
        dated: Boolean = false,
        scale: Float = 1f,
    ) {
        val mobile = form == PixroostFormFactor.Mobile
        runDesktopComposeUiTest(width = if (mobile) 360 else 840, height = 850) {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
                    PixroostTheme(formFactor = form) {
                        val close = remember { FocusRequester() }
                        if (video) {
                            val item = LibraryVisualCases.videos.state.groups.first().items.first()
                                .copy(takenAt = if (dated) Instant.fromEpochMilliseconds(0) else null)
                            LibraryVideoHeader(LibraryVideoState(item, name), {
                            }, {}, close, remember { FocusRequester() })
                        } else {
                            LibraryPhotoHeader(name, {}, {}, false, close)
                        }
                    }
                }
            }
            val tag = if (video) "library-video-close" else "library-photo-close"
            val button = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            val results = mutableListOf<TextLayoutResult>()
            val title = onNodeWithText(name, useUnmergedTree = true)
            title.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            val layout = results.single()
            val center = title.fetchSemanticsNode().boundsInRoot.top +
                (layout.getLineTop(0) + layout.getLineBottom(0)) / 2f
            assertEquals(center, button.center.y, 1f, "$tag $form $scale dated=$dated")
            if (mobile) assertTrue(button.width >= 48 && button.height >= 48)
            if (name.startsWith("Long")) assertTrue(layout.lineCount > 1)
        }
    }
}
