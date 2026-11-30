package app.pixroost.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.designsystem.ui.component.DangerButton
import app.pixroost.designsystem.ui.component.LabeledIconButton
import app.pixroost.designsystem.ui.component.LampButton
import app.pixroost.designsystem.ui.component.LinkButton
import app.pixroost.designsystem.ui.component.PrimaryButton
import app.pixroost.designsystem.ui.component.SecondaryButton
import app.pixroost.designsystem.ui.component.TonalButton
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ButtonInteractionTest {
    @Test
    fun `action variants dispatch clicks only while enabled`() = runDesktopComposeUiTest {
        val clicked = mutableListOf<String>()
        setContent {
            PixroostTheme(formFactor = PixroostFormFactor.Desktop) {
                Column {
                    ActionVariants(suffix = "", enabled = true, onClick = { clicked.add(it) })
                    ActionVariants(suffix = " disabled", enabled = false, onClick = clicked::add)
                }
            }
        }

        val role = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        for (name in listOf("Primary", "Tonal", "Secondary", "Danger", "Link", "Lamp")) {
            onNodeWithText(name).assert(role).assertIsEnabled().performTouchInput { click() }
            onNodeWithText("$name disabled").assert(role).assertIsNotEnabled().performTouchInput { click() }
            onNodeWithText("$name disabled").performSemanticsAction(SemanticsActions.OnClick)
        }
        runOnIdle { assertEquals(listOf("Primary", "Tonal", "Secondary", "Danger", "Link", "Lamp"), clicked) }
    }

    @Test
    fun `tab skips disabled icon button and enter invokes named action`() = runDesktopComposeUiTest {
        var clicks = 0
        setContent {
            PixroostTheme(formFactor = PixroostFormFactor.Desktop) {
                Column {
                    LabeledIconButton("Closed", { clicks++ }, enabled = false) { Spacer(Modifier) }
                    LabeledIconButton("Search photos", { clicks++ }) { Spacer(Modifier) }
                }
            }
        }

        onNodeWithContentDescription("Closed").assertIsNotEnabled().performTouchInput { click() }
        onRoot().performKeyInput { pressKey(Key.Tab) }
        onNodeWithContentDescription("Search photos")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertIsFocused()
            .performKeyInput { pressKey(Key.Enter) }
        runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun `mobile reserves 48 dp even when the fill is shorter`() = runDesktopComposeUiTest {
        setContent {
            PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                PrimaryButton("Open", {})
            }
        }

        assertEquals(48.dp, onNodeWithText("Open").getUnclippedBoundsInRoot().height)
    }

    @Test
    fun `icon slot keeps its own size inside the hit target on both form factors`() = runDesktopComposeUiTest {
        val cases = listOf(
            Triple(PixroostFormFactor.Mobile, 48.dp, 24.dp),
            Triple(PixroostFormFactor.Desktop, 32.dp, 16.dp),
        )
        val iconSizes = mutableMapOf<PixroostFormFactor, DpSize>()
        setContent {
            Column {
                for ((formFactor) in cases) {
                    PixroostTheme(formFactor = formFactor) {
                        val density = LocalDensity.current
                        LabeledIconButton(formFactor.name, {}) {
                            Canvas(
                                Modifier.fillMaxSize().onSizeChanged { size ->
                                    with(density) {
                                        iconSizes[formFactor] = DpSize(size.width.toDp(), size.height.toDp())
                                    }
                                },
                            ) {}
                        }
                    }
                }
            }
        }

        for ((formFactor, targetSize, iconSize) in cases) {
            val hitBounds = onNodeWithContentDescription(formFactor.name).getUnclippedBoundsInRoot()
            assertEquals(targetSize, hitBounds.width)
            assertEquals(targetSize, hitBounds.height)
            runOnIdle { assertEquals(DpSize(iconSize, iconSize), iconSizes[formFactor]) }
        }
    }

    @Test
    fun `desktop keeps the whole label and grows past 32 dp at 200 percent`() = runDesktopComposeUiTest(width = 210) {
        val label = "Найти фотографии в медиатеке"
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                PixroostTheme(formFactor = PixroostFormFactor.Desktop) {
                    PrimaryButton(label, {})
                }
            }
        }

        assertTrue(onNodeWithText(label).getUnclippedBoundsInRoot().height > 32.dp)
        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue(layouts.single().lineCount > 1)
        assertFalse(layouts.single().hasVisualOverflow)
    }

    @Composable
    private fun ActionVariants(
        suffix: String,
        enabled: Boolean,
        onClick: (String) -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Column(modifier) {
            PrimaryButton("Primary$suffix", { onClick("Primary$suffix") }, enabled = enabled)
            TonalButton("Tonal$suffix", { onClick("Tonal$suffix") }, enabled = enabled)
            SecondaryButton("Secondary$suffix", { onClick("Secondary$suffix") }, enabled = enabled)
            DangerButton("Danger$suffix", { onClick("Danger$suffix") }, enabled = enabled)
            LinkButton("Link$suffix", { onClick("Link$suffix") }, enabled = enabled)
            LampButton("Lamp$suffix", { onClick("Lamp$suffix") }, enabled = enabled)
        }
    }
}
