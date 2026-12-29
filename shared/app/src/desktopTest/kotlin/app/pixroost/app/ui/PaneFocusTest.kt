package app.pixroost.app.ui

import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.navigation.AppSections
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class PaneFocusTest {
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
