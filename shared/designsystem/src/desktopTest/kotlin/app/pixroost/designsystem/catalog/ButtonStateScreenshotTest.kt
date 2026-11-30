package app.pixroost.designsystem.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostLightColors
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.ButtonConstants
import app.pixroost.designsystem.ui.component.PrimaryButton
import io.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ButtonStateScreenshotTest {
    @Test
    fun `desktop primary button on mouse enter`() = withPrimaryButton { button ->
        button.performMouseInput { enter(center) }

        captureState("hover", FILL_SAMPLE_Y, stateLayer(ButtonConstants.DESKTOP_HOVER_ALPHA))
    }

    @Test
    fun `desktop primary button while the mouse is pressed`() = withPrimaryButton { button ->
        button.performMouseInput {
            enter(center)
            press()
        }
        try {
            captureState("pressed", FILL_SAMPLE_Y, stateLayer(ButtonConstants.PRESSED_ALPHA))
        } finally {
            button.performMouseInput { release() }
        }
    }

    @Test
    fun `desktop primary button after tab focus`() = withPrimaryButton { button ->
        onRoot().performKeyInput { pressKey(Key.Tab) }
        button.assertIsFocused()

        captureState("focus", FOCUS_SAMPLE_Y, PixroostLightColors.focus)
    }

    private fun withPrimaryButton(block: DesktopComposeUiTest.(SemanticsNodeInteraction) -> Unit) =
        runDesktopComposeUiTest(width = WINDOW_WIDTH, height = WINDOW_HEIGHT) {
            setContent {
                PixroostTheme(darkTheme = false, formFactor = PixroostFormFactor.Desktop) {
                    Column(
                        modifier = Modifier
                            .testTag(ScreenshotConstants.ROOT_TAG)
                            .background(PixroostTokens.colors.background)
                            .padding(CATALOG_PADDING.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PrimaryButton(LABEL, onClick = {})
                    }
                }
            }
            block(onNodeWithText(LABEL))
        }

    private fun DesktopComposeUiTest.captureState(name: String, sampleY: Int, expected: Color) {
        waitForIdle()
        val image = onNodeWithTag(ScreenshotConstants.ROOT_TAG).captureToImage()
        val sample = image.toPixelMap()[image.width / 2, sampleY]
        // Exercise rendering even when Roborazzi is not recording or verifying goldens.
        assertEquals(expected.toArgb(), sample.toArgb(), "Primary button $name pixel")
        image.captureRoboImage("${ScreenshotConstants.GOLDEN_DIR}/button_primary_desktop_light_$name.png")
    }

    private fun stateLayer(alpha: Float): Color =
        PixroostLightColors.onPrimary.copy(alpha = alpha).compositeOver(PixroostLightColors.primary)

    private companion object {
        const val WINDOW_WIDTH = 192
        const val WINDOW_HEIGHT = 96
        const val CATALOG_PADDING = 16
        const val LABEL = "Send to PC"

        // Desktop UI tests use 1 px/dp. Sample the fill above the label and the middle of the focus stroke.
        const val FILL_SAMPLE_Y = CATALOG_PADDING + 2
        const val FOCUS_SAMPLE_Y = CATALOG_PADDING - 3
    }
}
