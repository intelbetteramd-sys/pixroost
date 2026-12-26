package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_jump_month
import app.pixroost.feature.library.resources.feed_refresh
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
class LibraryScreenTest {
    @Test
    fun `empty desktop feed shows the source warning and keeps refresh available`() = runComposeUiTest {
        val warning = "Folder updates unavailable"
        var refresh = ""
        var requests = 0
        setContent {
            PixroostTheme(formFactor = PixroostFormFactor.Desktop) {
                refresh = stringResource(Res.string.feed_refresh)
                LibraryScreen(
                    LibraryFeedState(loading = false),
                    {},
                    {},
                    {},
                    {},
                    thumbnail = { _, _ -> },
                    sourceWarning = warning,
                    onRefresh = { requests++ },
                )
            }
        }

        onNodeWithText(warning).assertIsDisplayed()
        onNodeWithText(runOnIdle { refresh }).performClick()
        runOnIdle { assertEquals(1, requests) }
    }

    @Test
    fun `fifty thousand entries compose only the viewport before and after a distant scroll`() = runComposeUiTest {
        val total = 50_000
        val day = FeedTestData.february
        val items = List(total) { FeedTestData.item(it + 1L) }
        val composed = mutableSetOf<Long>()
        val state = LibraryFeedState(
            groups = listOf(LibraryDateGroup(day, items)),
            timeline = listOf(LibraryTimelineEntry(day, total.toLong(), LibraryCursor(null, 1))),
            loading = false,
            totalCount = total.toLong(),
        )
        setContent {
            PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                Box(Modifier.size(320.dp, 440.dp)) {
                    LibraryScreen(state, {}, {}, {}, {}, windowWidthDp = 320.dp, thumbnail = { item, modifier ->
                        SideEffect { composed.add(item.assetId) }
                        Spacer(modifier.testTag("media-${item.assetId}"))
                    })
                }
            }
        }

        onNodeWithTag("media-1", useUnmergedTree = true).assertIsDisplayed()
        runOnIdle { assertTrue(composed.size in 1..150, "Composed ${composed.size} thumbnails initially") }

        onNode(hasScrollToIndexAction()).performScrollToIndex(total + 1)
        onNodeWithTag("media-$total", useUnmergedTree = true).assertIsDisplayed()
        runOnIdle { assertTrue(composed.size in 1..300, "Composed ${composed.size} thumbnails across both viewports") }
    }

    @Test
    fun `dragging the timeline at two hundred percent text seeks once on release`() = runComposeUiTest {
        val months = listOf(FeedTestData.february, FeedTestData.january, null)
        val state = LibraryFeedState(
            groups = listOf(LibraryDateGroup(months.first(), listOf(FeedTestData.item(1)))),
            timeline = months.mapIndexed { index, month ->
                LibraryTimelineEntry(month, 1, LibraryCursor(null, index + 1L))
            },
            loading = false,
        )
        val targets = mutableListOf<LocalDate?>()
        var description = ""
        setContent {
            val label = stringResource(Res.string.feed_jump_month)
            SideEffect { description = label }
            val density = Density(LocalDensity.current.density, fontScale = 2f)
            CompositionLocalProvider(LocalDensity provides density) {
                PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                    Box(Modifier.size(280.dp, 440.dp)) {
                        LibraryScreen(
                            state,
                            {},
                            {},
                            { targets.add(it) },
                            {},
                            windowWidthDp = 280.dp,
                            thumbnail = { _, modifier -> Spacer(modifier) },
                        )
                    }
                }
            }
        }

        runOnIdle { description }.let { label ->
            onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.RequestFocus) { it() }
            onNodeWithContentDescription(label).performTouchInput {
                swipe(start = topCenter, end = Offset(centerX, height * 12f))
            }
        }
        runOnIdle { assertEquals(listOf<LocalDate?>(null), targets) }
    }
}
