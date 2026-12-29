package app.pixroost.app.ui.firstrun

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Compose evidence only: Android permission dialogs, insets and process death need device checks. */
@OptIn(ExperimentalTestApi::class)
class FirstRunScreenTest {
    @Test
    fun `sampled locale theme scale and viewport matrix keeps all steps readable and actionable`() {
        for (case in FirstRunTestConstants.cases) {
            for (step in FirstRunStep.entries) {
                FirstRunTestHost.run(case, step) { actions ->
                    onNodeWithTag(FirstRunTestConstants.ROOT).assertIsDisplayed()
                    val (title, primaryLabel) = FirstRunExpectedText.labels(case.language, step)
                    onNodeWithTag(FirstRunTestConstants.TITLE).assertTextEquals(title)
                    onNodeWithTag(FirstRunTestConstants.PRIMARY).assertTextEquals(primaryLabel)
                    if (step != FirstRunStep.Welcome) {
                        onNodeWithTag(FirstRunTestConstants.SECONDARY)
                            .assertTextEquals(FirstRunExpectedText.secondary(case.language, step))
                    }
                    FirstRunLayoutAssertions.reveal(onNodeWithTag(FirstRunTestConstants.TITLE))
                    onNodeWithTag(FirstRunTestConstants.ERROR).assertDoesNotExist()
                    FirstRunTestHost.capture(this, case, "${step.name}-title")
                    FirstRunLayoutAssertions.text(this)
                    if (step != FirstRunStep.Welcome) FirstRunLayoutAssertions.firstLines(this)
                    val primary = FirstRunLayoutAssertions.button(this, FirstRunTestConstants.PRIMARY)
                    // Capture before input to exclude pressed/ripple state from the evidence.
                    FirstRunTestHost.capture(this, case, "${step.name}-actions")
                    primary.assertHasClickAction().assertIsEnabled().performTouchInput { click() }
                    assertEquals(listOf("primary"), actions, "${case.name} $step")
                    if (step == FirstRunStep.Welcome) {
                        onNodeWithTag(FirstRunTestConstants.SECONDARY).assertDoesNotExist()
                    } else {
                        val secondary = FirstRunLayoutAssertions.button(this, FirstRunTestConstants.SECONDARY)
                        secondary.assertHasClickAction().assertIsEnabled().performTouchInput { click() }
                        assertEquals(listOf("primary", "secondary"), actions, "${case.name} $step")
                        FirstRunLayoutAssertions.actionsDoNotOverlap(this)
                    }
                }
            }
        }
    }

    @Test
    fun `permission groups and selection availability have readable localized actions`() {
        for (language in listOf("ru", "en")) {
            val case = FirstRunTestCase(language = language, fontScale = 2f)
            for (group in GalleryPermissionGroup.entries) {
                FirstRunTestHost.run(case, FirstRunStep.Settings, group = group) {
                    val path = FirstRunExpectedText.permissionPath(language, group)
                    FirstRunLayoutAssertions.reveal(onNodeWithText(path, useUnmergedTree = true))
                    FirstRunTestHost.capture(this, case, "Settings-$group")
                    FirstRunLayoutAssertions.text(this)
                }
            }
            for (canSelect in listOf(false, true)) verifyMediaChoice(case, canSelect)
            for (partial in PartialGalleryAccess.entries) {
                FirstRunTestHost.run(case, FirstRunStep.Limited, partial = partial) {
                    onNodeWithText(FirstRunExpectedText.limitedBody(language, partial)).assertExists()
                    FirstRunLayoutAssertions.text(this)
                    FirstRunTestHost.capture(this, case, "Limited-$partial")
                }
            }
        }
    }

    @Test
    fun `error is readable and busy prevents either callback`() {
        for (step in FirstRunStep.entries) {
            val case = FirstRunTestCase(height = 640, fontScale = 2f, dark = true)
            FirstRunTestHost.run(case, step, error = true) { actions ->
                FirstRunLayoutAssertions.reveal(onNodeWithTag(FirstRunTestConstants.ERROR))
                    .assertTextEquals(FirstRunExpectedText.error(case.language, step))
                FirstRunTestHost.capture(this, case, "${step.name}-error")
                FirstRunLayoutAssertions.text(this)
                FirstRunLayoutAssertions.button(this, FirstRunTestConstants.PRIMARY).performClick()
                assertEquals(listOf("primary"), actions)
            }
            FirstRunTestHost.run(case, step, busy = true) { actions ->
                val tags = if (step == FirstRunStep.Welcome) {
                    listOf(FirstRunTestConstants.PRIMARY)
                } else {
                    listOf(FirstRunTestConstants.PRIMARY, FirstRunTestConstants.SECONDARY)
                }
                for (tag in tags) {
                    FirstRunLayoutAssertions.button(this, tag).assertIsNotEnabled()
                        .performTouchInput { click() }
                }
                assertEquals(emptyList(), actions, "Busy $step dispatched an action")
                FirstRunTestHost.capture(this, case, "${step.name}-busy")
            }
        }
    }

    @Test
    fun focusRingFitsAfterKeyboardNavigationInLandscape() {
        val case = FirstRunTestCase(width = 800, height = 320, language = "en")
        FirstRunTestHost.run(case, FirstRunStep.Access) {
            for (tag in listOf(FirstRunTestConstants.PRIMARY, FirstRunTestConstants.SECONDARY)) {
                onNodeWithTag(FirstRunTestConstants.ROOT).performKeyInput { pressKey(Key.Tab) }
                waitForIdle()
                val focused = onNodeWithTag(tag).assertIsFocused().fetchSemanticsNode()
                val bottom = focused.positionInRoot.y + focused.size.height
                assertTrue(focused.positionInRoot.y >= 5f && bottom <= case.height - 5f, "$tag: $bottom")
                FirstRunTestHost.capture(this, case, "focus-$tag")
            }
        }
    }

    private fun verifyMediaChoice(case: FirstRunTestCase, canSelect: Boolean) {
        val step = FirstRunStep.Access
        val language = case.language
        FirstRunTestHost.run(case, step, canSelect = canSelect) { actions ->
            val selection = onNodeWithText(FirstRunExpectedText.selection(language))
            if (canSelect) selection.assertExists() else selection.assertDoesNotExist()
            FirstRunLayoutAssertions.text(this)
            FirstRunTestHost.capture(this, case, "$step-select-$canSelect")
            FirstRunLayoutAssertions.button(this, FirstRunTestConstants.PRIMARY)
                .assertIsEnabled().performClick()
            FirstRunLayoutAssertions.button(this, FirstRunTestConstants.SECONDARY)
                .assertIsEnabled().performClick()
            assertEquals(listOf("primary", "secondary"), actions)
        }
    }
}
