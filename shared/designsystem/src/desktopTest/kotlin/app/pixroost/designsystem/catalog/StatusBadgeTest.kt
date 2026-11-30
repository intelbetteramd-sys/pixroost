package app.pixroost.designsystem.catalog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.designsystem.ui.component.StatusBadge
import app.pixroost.designsystem.ui.model.StatusBadgeTone
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class StatusBadgeTest {
    @Test
    fun `badges expose their text without click actions`() = runDesktopComposeUiTest {
        setContent {
            PixroostTheme {
                MarksCatalogBadges()
            }
        }

        val labels = listOf(
            MarksCatalogConstants.VERIFIED,
            MarksCatalogConstants.SAVED_AT_HOME,
            MarksCatalogConstants.AUTO_ARCHIVE,
            MarksCatalogConstants.MARKED,
            MarksCatalogConstants.COPY,
            MarksCatalogConstants.BETTER_QUALITY,
            MarksCatalogConstants.NEARLY_FULL,
            MarksCatalogConstants.VERIFIED_EN,
            MarksCatalogConstants.SAVED_AT_HOME_EN,
            MarksCatalogConstants.COPY_EN,
        )
        for (label in labels) {
            onNodeWithText(label).assertHasNoClickAction()
        }
        onAllNodes(hasClickAction(), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `a narrow badge wraps its full text at 200 percent and hides its icon description`() = runDesktopComposeUiTest {
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, ScreenshotConstants.FONT_SCALE_LARGEST),
            ) {
                PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                    StatusBadge(
                        text = MarksCatalogConstants.SAVED_AT_HOME,
                        tone = StatusBadgeTone.Lamp,
                        modifier = Modifier.width(MarksCatalogConstants.NARROW_BADGE_WIDTH.dp),
                    ) {
                        Box(Modifier.semantics { contentDescription = MarksCatalogConstants.DECORATIVE_ICON })
                    }
                }
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText(MarksCatalogConstants.SAVED_AT_HOME)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertTrue(layout.lineCount > 1)
        assertFalse(layout.hasVisualOverflow)
        onAllNodesWithContentDescription(MarksCatalogConstants.DECORATIVE_ICON).assertCountEquals(0)
    }
}
