package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_jump_month
import app.pixroost.feature.library.ui.component.LibraryGridConstants
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryDateGroup
import app.pixroost.library.domain.model.LibraryTimelineEntry
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LibraryFastScrollLingerTest {
    @Test
    fun `slow swipe leaves a draggable handle then timeout restores right tile taps`() =
        runDesktopComposeUiTest(width = 320, height = 440) {
            val day = FeedTestData.february
            val state = LibraryFeedState(
                groups = listOf(LibraryDateGroup(day, List(300) { FeedTestData.item(it + 1L) })),
                timeline = listOf(
                    LibraryTimelineEntry(day, 300, LibraryCursor(null, 300)),
                    LibraryTimelineEntry(null, 1, LibraryCursor(null, 1)),
                ),
                loading = false,
            )
            var handleLabel = ""
            val targets = mutableListOf<LocalDate?>()
            val opened = mutableListOf<Long>()
            setContent {
                val label = stringResource(Res.string.feed_jump_month)
                SideEffect { handleLabel = label }
                PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                    LibraryScreen(
                        state,
                        {},
                        {},
                        { targets.add(it) },
                        {},
                        thumbnail = { item, modifier -> Spacer(modifier.testTag("media-${item.assetId}")) },
                        onOpen = { opened.add(it.assetId) },
                    )
                }
            }
            val grid = onNode(hasScrollToIndexAction())
            mainClock.autoAdvance = false
            grid.performTouchInput {
                down(Offset(width - 8f, height * .7f))
                moveTo(Offset(width - 8f, height * .7f - 150f), delayMillis = 500)
            }
            mainClock.advanceTimeBy(32)
            grid.performTouchInput {
                advanceEventTime(250)
                up()
            }
            mainClock.advanceTimeBy(300)
            val handle = onNodeWithContentDescription(runOnIdle { handleLabel })
            handle.performTouchInput {
                down(center)
                moveTo(Offset(centerX, height * 12f), delayMillis = 500)
            }
            mainClock.advanceTimeBy(LibraryGridConstants.SCROLLER_LINGER_MS + 64)
            runOnIdle { assertTrue(targets.isEmpty()) }
            handle.performTouchInput { up() }
            mainClock.advanceTimeBy(32)
            runOnIdle { assertEquals(listOf<LocalDate?>(null), targets) }
            mainClock.advanceTimeBy(LibraryGridConstants.SCROLLER_LINGER_MS + 64)
            mainClock.autoAdvance = true

            val rightmost = firstRightTile()
            val tag = rightmost.config[SemanticsProperties.TestTag]
            assertTrue(rightmost.boundsInRoot.top < 48f)
            onNodeWithTag(tag, useUnmergedTree = true).performTouchInput { click() }
            runOnIdle { assertEquals(listOf(tag.removePrefix("media-").toLong()), opened) }
        }

    private fun DesktopComposeUiTest.firstRightTile(): SemanticsNode = onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.TestTag),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().filter {
        it.config[SemanticsProperties.TestTag].startsWith("media-") &&
            it.boundsInRoot.height > 0 && it.boundsInRoot.right > 310f
    }.minBy { it.boundsInRoot.top }
}
