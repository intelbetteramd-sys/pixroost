package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.designsystem.theme.PixroostTokens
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
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            // A separate reference line, outside the header and its wrapping constraints.
                            Text("Ag", style = PixroostTokens.typography.heading)
                            val close = remember { FocusRequester() }
                            if (video) {
                                val item = LibraryVisualCases.videos.state.groups.first().items.first()
                                    .copy(takenAt = if (dated) Instant.fromEpochMilliseconds(0) else null)
                                LibraryVideoHeader(
                                    state = LibraryVideoState(item, name),
                                    onClose = {},
                                    onWhere = {},
                                    close = close,
                                    where = remember { FocusRequester() },
                                )
                            } else {
                                LibraryPhotoHeader(name, {}, {}, false, close)
                            }
                        }
                    }
                }
            }
            val tag = if (video) "library-video-close" else "library-photo-close"
            val button = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            val singleLine = onNodeWithText("Ag").fetchSemanticsNode().boundsInRoot.height
            val title = onNodeWithText(name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val center = title.top + singleLine / 2f
            assertTrue(singleLine > 0f)
            assertEquals(center, button.center.y, 1f, "$tag $form $scale dated=$dated button=$button title=$title")
            if (mobile) assertTrue(button.width >= 48 && button.height >= 48)
            if (name.startsWith("Long")) assertTrue(title.height > singleLine)
        }
    }
}
