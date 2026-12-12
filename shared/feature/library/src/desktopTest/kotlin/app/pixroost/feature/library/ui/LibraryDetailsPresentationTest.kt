package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class LibraryDetailsPresentationTest {
    @Test
    fun `the divider is included in the minimum readable feed width`() =
        runDesktopComposeUiTest(width = 900, height = 800) {
            var bodyWidth by mutableStateOf(640.dp)
            setContent {
                PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                    Box(Modifier.width(bodyWidth).height(700.dp)) {
                        LibraryDetailsLayout(
                            LibraryDetailsVisualFixtures.state,
                            {},
                            {},
                            {},
                            { _, modifier -> Spacer(modifier) },
                        ) { _, _ -> Spacer(Modifier) }
                    }
                }
            }
            onNodeWithTag("where-details-sheet", useUnmergedTree = true).assertExists()
            onNodeWithTag("where-details-panel", useUnmergedTree = true).assertDoesNotExist()
            runOnIdle { bodyWidth = 641.dp }
            onNodeWithTag("where-details-panel", useUnmergedTree = true).assertExists()
            onNodeWithTag("where-details-sheet", useUnmergedTree = true).assertDoesNotExist()
        }
}
