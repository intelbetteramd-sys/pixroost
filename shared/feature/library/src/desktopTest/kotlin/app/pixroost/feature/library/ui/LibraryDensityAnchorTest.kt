package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_actions
import app.pixroost.feature.library.resources.feed_density_columns
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LibraryDensityAnchorTest {
    @Test
    fun `external menu controller change from three to six keeps a partially clipped asset visible`() =
        runDesktopComposeUiTest(width = 360, height = 700) {
            val data = FakeLibraryFeedDataSource().apply {
                readPage = { _, _ -> FeedTestData.page(FeedTestData.february, *LongArray(100) { it + 1L }) }
            }
            lateinit var feed: LibraryFeedController
            var actionsLabel = ""
            var sixLabel = ""
            setContent {
                val scope = rememberCoroutineScope()
                val controller = remember(scope) { LibraryFeedController(data, scope, TimeZone.UTC) }
                val state by controller.state.collectAsState()
                val actions = stringResource(Res.string.feed_actions)
                val six = stringResource(Res.string.feed_density_columns, 6)
                SideEffect {
                    feed = controller
                    actionsLabel = actions
                    sixLabel = six
                }
                PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                    Column {
                        LibraryFeedActions(
                            false,
                            null,
                            null,
                            null,
                            selectedColumns = state.selectedColumns,
                            onSelectDensity = controller::selectDensity,
                        )
                        Box(Modifier.size(360.dp, 600.dp)) {
                            LibraryFeedRoute(
                                controller,
                                thumbnail = { item, modifier -> Spacer(modifier.testTag("media-${item.assetId}")) },
                            )
                        }
                    }
                }
            }
            val controller = runOnIdle { feed }
            runOnIdle { controller.selectDensity(3) }
            waitUntil { controller.state.value.selectedColumns == 3 && controller.state.value.groups.isNotEmpty() }
            val grid = onNode(hasScrollToIndexAction())
            grid.performScrollToIndex(44)
            grid.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100f) }
            val anchor = runOnIdle { assertNotNull(controller.state.value.anchor) }
            assertTrue(anchor.scrollOffset >= 90)
            val tag = "media-${anchor.cursor.assetId}"
            onNodeWithTag(tag, useUnmergedTree = true).assertIsDisplayed()

            onNodeWithContentDescription(runOnIdle { actionsLabel }).performClick()
            onNodeWithText(runOnIdle { sixLabel }).performClick()
            val bounds = onNodeWithTag(tag, useUnmergedTree = true)
                .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(bounds.height >= bounds.width / 2 - 1f)
            runOnIdle {
                val restored = assertNotNull(controller.state.value.anchor)
                assertEquals(6, controller.state.value.selectedColumns)
                assertEquals(anchor.cursor.assetId, restored.cursor.assetId)
                assertTrue(restored.scrollOffset in 0 until anchor.scrollOffset)
            }
        }
}
