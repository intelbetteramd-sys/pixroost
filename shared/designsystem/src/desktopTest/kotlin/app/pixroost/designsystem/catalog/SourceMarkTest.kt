package app.pixroost.designsystem.catalog

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.designsystem.ui.component.SourceMark
import app.pixroost.designsystem.ui.model.SourceMarkKind
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class SourceMarkTest {
    @Test
    fun `the parent supplies the source name and the letter is decorative`() = runDesktopComposeUiTest {
        setContent {
            PixroostTheme {
                Row(Modifier.semantics(mergeDescendants = true) {}) {
                    SourceMark(SourceMarkKind.Yandex, Modifier.testTag(MarksCatalogConstants.SOURCE_TAG))
                    SourceMark(SourceMarkKind.Yandex, thumbnail = true)
                    Text(MarksCatalogConstants.YANDEX_LABEL)
                }
            }
        }

        onNodeWithText(MarksCatalogConstants.YANDEX_LABEL).assertExists()
        onAllNodesWithText(MarksCatalogConstants.SOURCE_LETTER).assertCountEquals(0)
        onNodeWithTag(MarksCatalogConstants.SOURCE_TAG, useUnmergedTree = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility))
    }
}
