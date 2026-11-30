package app.pixroost.designsystem.component

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.designsystem.ui.component.ArchiveStatus
import app.pixroost.designsystem.ui.model.ArchiveStatusState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ArchiveStatusTest {
    @Test
    fun `off status is neutral and only its explicit button enables archive`() = runDesktopComposeUiTest {
        var opens = 0
        var enables = 0
        setContent {
            PixroostTheme {
                ArchiveStatus(
                    ArchiveStatusState.Off("Auto-archive off", "Phone photos are not yet on PC", "Enable"),
                    { opens++ },
                    { enables++ },
                    Modifier.testTag("status"),
                )
            }
        }
        onNodeWithTag("status").assertHasNoClickAction()
        runOnIdle { assertEquals(0, enables) }
        onRoot().performKeyInput { pressKey(Key.Tab) }
        onNodeWithText("Enable").assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        runOnIdle {
            assertEquals(1, enables)
            assertEquals(0, opens)
        }
    }

    @Test
    fun `saved status opens devices without enabling archive`() = runDesktopComposeUiTest {
        var opens = 0
        var enables = 0
        setContent {
            PixroostTheme {
                ArchiveStatus(
                    ArchiveStatusState.Verified("Phone photos are on PC Home", "Verified at 14:20"),
                    { opens++ },
                    { enables++ },
                    Modifier.testTag("status"),
                )
            }
        }
        onNodeWithTag("status").performClick()
        runOnIdle {
            assertEquals(1, opens)
            assertEquals(0, enables)
        }
    }

    @Test
    fun `a narrow mobile status keeps the enable word whole at normal text size`() = runDesktopComposeUiTest {
        val label = "Включить"
        setContent {
            PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                ArchiveStatus(
                    ArchiveStatusState.Off("Автоархив выключен", "20 412 фото ещё не на ПК «Дом»", label),
                    {},
                    {},
                    Modifier.width(328.dp),
                )
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1, layouts.single().lineCount)
        assertEquals(label.length, layouts.single().getLineEnd(0))
    }

    @Test
    fun `a long localized action moves below the status instead of taking its width`() = runDesktopComposeUiTest {
        val title = "Автоархив выключен"
        val description = "Фото ещё не на ПК «Дом»"
        val label = "Включить автоматическое архивирование"
        setContent {
            PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                ArchiveStatus(ArchiveStatusState.Off(title, description, label), {}, {}, Modifier.width(328.dp))
            }
        }
        val descriptionBounds = onNodeWithText(description).getUnclippedBoundsInRoot()
        val actionBounds = onNodeWithText(label).getUnclippedBoundsInRoot()
        assertTrue(actionBounds.top >= descriptionBounds.bottom)
        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText(title, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(layouts.single().hasVisualOverflow)
    }

    @Test
    fun `off status retains full text at 200 percent in a phone width`() = runDesktopComposeUiTest {
        val title = "Автоархив выключен"
        val description = "20 412 фото ещё не на ПК «Дом»"
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                    ArchiveStatus(
                        ArchiveStatusState.Off(title, description, "Включить"),
                        {},
                        {},
                        Modifier.width(360.dp),
                    )
                }
            }
        }
        for (text in listOf(title, description, "Включить")) {
            val layouts = mutableListOf<TextLayoutResult>()
            onNodeWithText(text, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertFalse(layout.didOverflowHeight, text)
            // Centered labels can keep a wider paragraph than the measured text. Check the visible line widths.
            for (line in 0 until layout.lineCount) {
                assertTrue(layout.getLineRight(line) - layout.getLineLeft(line) <= layout.size.width + 1f, text)
                assertFalse(layout.isLineEllipsized(line), text)
            }
            assertEquals(text.length, layout.getLineEnd(layout.lineCount - 1), text)
        }
    }
}
