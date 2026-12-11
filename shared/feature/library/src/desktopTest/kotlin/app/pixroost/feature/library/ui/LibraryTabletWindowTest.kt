package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_actions
import app.pixroost.feature.library.resources.feed_density
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryDateGroup
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LibraryTabletWindowTest {
    @Test
    fun `wide tablet keeps adaptive grid and hides phone density after the rail narrows its body`() =
        runDesktopComposeUiTest(width = 840, height = 700) {
            val state = LibraryFeedState(
                groups = listOf(LibraryDateGroup(FeedTestData.february, List(30) { FeedTestData.item(it + 1L) })),
                loading = false,
            )
            var actionsLabel = ""
            var densityLabel = ""
            setContent {
                val actions = stringResource(Res.string.feed_actions)
                val density = stringResource(Res.string.feed_density)
                SideEffect {
                    actionsLabel = actions
                    densityLabel = density
                }
                PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                    Column {
                        LibraryFeedActions(false, null, null, {}, onSelectDensity = {})
                        Box(Modifier.size(580.dp, 600.dp)) {
                            LibraryScreen(
                                state,
                                {},
                                {},
                                {},
                                {},
                                thumbnail = { item, modifier -> Spacer(modifier.testTag("media-${item.assetId}")) },
                            )
                        }
                    }
                }
            }
            val first = onNodeWithTag("media-1", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val fifth = onNodeWithTag("media-5", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertEquals(first.top, fifth.top)
            onNodeWithContentDescription(runOnIdle { actionsLabel }).performClick()
            onNodeWithText(runOnIdle { densityLabel }).assertDoesNotExist()
        }
}
