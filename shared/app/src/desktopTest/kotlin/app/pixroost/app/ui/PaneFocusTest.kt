package app.pixroost.app.ui

import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.navigation.AppSections
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PaneFocusTest {
    @Test
    fun `desktop focus ring stays on screen above neighbouring rows while scrolling`() {
        val platform = AppPlatform.Desktop
        val sections = AppSections.forPlatform(platform)
        for (dark in listOf(false, true)) {
            runDesktopComposeUiTest(width = 480, height = 210) {
                setContent { PixroostApp(sections, platform, darkTheme = dark) }
                for (destination in sections.all) {
                    onRoot().performKeyInput { pressKey(Key.Tab) }
                    val item = onNodeWithTag(
                        NavigationTestTags.item(destination),
                    ).assertIsFocused().fetchSemanticsNode()
                    val bounds = item.boundsInRoot
                    val pixels = onRoot().captureToImage().toPixelMap()
                    val x = bounds.center.x.toInt()
                    val y = bounds.center.y.toInt()
                    val top = bounds.top.toInt() - 4
                    val bottom = bounds.bottom.toInt() + 3
                    assertTrue(top >= 0 && bottom < pixels.height, "$destination: $bounds")
                    val ring = pixels[x, top]
                    assertTrue(ring != pixels[x, top + 2], "$destination: no gap above")
                    assertEquals(ring, pixels[x, bottom])
                    assertEquals(ring, pixels[bounds.left.toInt() - 4, y])
                    assertEquals(ring, pixels[bounds.right.toInt() + 3, y])
                }
            }
        }
    }

    @Test
    fun `returning from the tray continues tab order at the previously focused item`() =
        runDesktopComposeUiTest(width = 700, height = 260) {
            val pane = PaneFocus()
            val platform = AppPlatform.Desktop
            val sections = AppSections.forPlatform(platform)
            lateinit var manager: FocusManager
            setContent {
                manager = LocalFocusManager.current
                PixroostApp(sections, platform, paneFocus = pane)
            }
            repeat(sections.all.indexOf(AppDestination.Archive) + 1) {
                onRoot().performKeyInput { pressKey(Key.Tab) }
            }
            val archive = onNodeWithTag(NavigationTestTags.item(AppDestination.Archive))
            archive.assertIsFocused()
            runOnIdle {
                pane.save()
                manager.clearFocus()
            }
            waitForIdle()
            runOnIdle { pane.restore() }
            archive.assertIsFocused()
            onRoot().performKeyInput {
                pressKey(Key.Tab)
                pressKey(Key.Enter)
            }
            onNodeWithTag(NavigationTestTags.item(AppDestination.Devices)).assertIsFocused().assertIsSelected()
        }
}
