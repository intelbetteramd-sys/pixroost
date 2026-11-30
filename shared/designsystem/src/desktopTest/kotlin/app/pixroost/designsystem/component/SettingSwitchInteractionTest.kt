package app.pixroost.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.designsystem.ui.component.SettingSwitch
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SettingSwitchInteractionTest {
    @Test
    fun `switch exposes checked state and toggles with touch and keyboard`() = runDesktopComposeUiTest {
        val changes = mutableListOf<Boolean>()
        setContent {
            PixroostTheme(formFactor = PixroostFormFactor.Desktop) {
                var checked by remember { mutableStateOf(false) }
                Column {
                    SettingSwitch(false, { changes.add(it) }, "Unavailable", enabled = false)
                    SettingSwitch(
                        checked = checked,
                        onCheckedChange = {
                            changes.add(it)
                            checked = it
                        },
                        label = "Receive photos",
                    )
                }
            }
        }

        val disabled = onNodeWithText("Unavailable").assertIsNotEnabled().assertIsOff()
        disabled.performTouchInput { click() }
        disabled.performSemanticsAction(SemanticsActions.OnClick)
        val active = onNodeWithText("Receive photos")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertIsOff()
        active.performTouchInput { click() }.assertIsOn()
        onRoot().performKeyInput { pressKey(Key.Tab) }
        active.assertIsFocused().performKeyInput { pressKey(Key.Spacebar) }.assertIsOff()
        runOnIdle { assertEquals(listOf(true, false), changes) }
    }

    @Test
    fun `mobile switch label shares the 48 dp interaction target`() = runDesktopComposeUiTest {
        setContent {
            PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                SettingSwitch(false, {}, "Принимать фото")
            }
        }

        assertEquals(48.dp, onNodeWithText("Принимать фото").getUnclippedBoundsInRoot().height)
    }
}
