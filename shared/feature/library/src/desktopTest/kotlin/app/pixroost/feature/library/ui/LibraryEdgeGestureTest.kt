package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryDateGroup
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.library.domain.model.LibraryTimelineEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@OptIn(ExperimentalTestApi::class)
class LibraryEdgeGestureTest {
    @Test
    fun `rightmost photo receives a tap and one pointer scroll through the hidden scroller`() = runComposeUiTest {
        val day = FeedTestData.february
        val state = LibraryFeedState(
            groups = listOf(LibraryDateGroup(day, List(300) { FeedTestData.item(it + 1L) })),
            timeline = listOf(
                LibraryTimelineEntry(day, 300, LibraryCursor(null, 300)),
                LibraryTimelineEntry(null, 1, LibraryCursor(null, 1)),
            ),
            loading = false,
        )
        val opened = mutableListOf<LibraryItem>()
        var viewport: LibraryFeedAnchor? = null
        setContent {
            PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                Box(Modifier.size(320.dp, 440.dp)) {
                    LibraryScreen(
                        state, {}, {}, {}, {},
                        thumbnail = { item, modifier -> Spacer(modifier.testTag("media-${item.assetId}")) },
                        onOpen = { opened.add(it) },
                        onViewport = { anchor, _ -> viewport = anchor },
                        windowWidthDp = 320.dp,
                    )
                }
            }
        }
        onNodeWithTag("media-4", useUnmergedTree = true).performTouchInput { click() }
        runOnIdle { assertEquals(listOf(4L), opened.map { it.assetId }) }
        onNodeWithTag("media-4", useUnmergedTree = true).performTouchInput {
            swipe(start = center, end = Offset(centerX, centerY - 300f), durationMillis = 500)
        }
        runOnIdle {
            assertNotNull(viewport)
            assertEquals(1, opened.size)
        }
    }
}
