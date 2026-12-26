package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.ui.PixroostApp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.data.LibraryDetailsDataSource
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.where_close
import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryAssetDetails
import app.pixroost.library.domain.model.LibraryDateGroup
import app.pixroost.library.domain.model.LibraryItem
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LibraryDetailsViewportTest {
    @Test
    fun `a narrower fixed grid clamps the old row offset and append keeps the latest viewport`() =
        runDesktopComposeUiTest(width = 360, height = 700) {
            val fixture = Fixture()
            setContent { fixture.NarrowFeed() }
            val grid = onNodeWithTag(GRID)
            grid.performScrollToIndex(44)
            grid.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100f) }
            val before = anchor(fixture)
            assertTrue(before.scrollOffset >= 90)

            runOnIdle { fixture.feedWidth = 240.dp }
            waitForIdle()

            tile(before.cursor.assetId).assertIsDisplayed()
            val resized = anchor(fixture)
            assertEquals(before.cursor.assetId, resized.cursor.assetId)
            assertTrue(resized.scrollOffset in 1 until before.scrollOffset)

            grid.performScrollToIndex(80)
            grid.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 13f) }
            val latest = anchor(fixture)
            assertTrue(latest.cursor.assetId != before.cursor.assetId)
            val top = tile(latest.cursor.assetId).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
            runOnIdle { fixture.appendPage() }
            waitForIdle()

            assertEquals(latest, anchor(fixture))
            assertEquals(
                top,
                tile(latest.cursor.assetId).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top,
                absoluteTolerance = 1f,
            )
        }

    @Test
    fun `closing the large text tablet sheet returns focus to the scrolled grid tile`() =
        runDesktopComposeUiTest(width = 840, height = 700) {
            val fixture = Fixture()
            setContent { fixture.App(AppPlatform.Mobile) }
            val grid = onNodeWithTag(GRID)
            grid.performScrollToIndex(44)
            grid.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
            val selected = anchor(fixture).cursor.assetId
            tile(selected).assertIsDisplayed().performTouchInput { click() }
            onNodeWithTag(PANEL).assertIsDisplayed()

            runOnIdle { fixture.fontScale = 2f }
            waitForIdle()

            onNodeWithTag(PANEL).assertDoesNotExist()
            onNodeWithTag(SHEET).assertIsDisplayed()
            onNodeWithContentDescription(runOnIdle { fixture.closeLabel })
                .assertIsFocused().performKeyInput { pressKey(Key.Enter) }
            waitForIdle()

            onNodeWithTag(SHEET).assertDoesNotExist()
            tile(selected).assertIsDisplayed().assertIsFocused()
        }

    @Test
    fun `escape from navigation closes the pane and focuses the grid when the selected tile is offscreen`() =
        runDesktopComposeUiTest(width = 1280, height = 720) {
            val fixture = Fixture()
            setContent { fixture.App(AppPlatform.Desktop) }
            val grid = onNodeWithTag(GRID)
            grid.performScrollToIndex(44)
            val selected = anchor(fixture).cursor.assetId
            tile(selected).performTouchInput { click() }
            onNodeWithTag(PANEL).assertIsDisplayed()

            grid.performScrollToIndex(140)
            grid.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 13f) }
            val latest = anchor(fixture)
            val before = tile(latest.cursor.assetId).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
            tile(selected).assertDoesNotExist()
            val navigation = onNodeWithTag("nav-item-storages")
            navigation.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
            navigation.assertIsFocused()
            runOnIdle { assertEquals(selected, fixture.controller.state.value.selectedItem?.assetId) }
            navigation.performKeyInput { pressKey(Key.Escape) }
            waitForIdle()

            onNodeWithTag(PANEL).assertDoesNotExist()
            grid.assertIsFocused()
            tile(selected).assertDoesNotExist()
            assertEquals(
                before,
                tile(latest.cursor.assetId).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top,
                absoluteTolerance = 1f,
            )
        }

    private fun DesktopComposeUiTest.anchor(fixture: Fixture): LibraryFeedAnchor =
        runOnIdle { assertNotNull(fixture.feed.anchor) }

    private fun DesktopComposeUiTest.tile(assetId: Long) = onNodeWithTag("library-tile-$assetId")

    private class Fixture {
        var feed by mutableStateOf(
            LibraryFeedState(
                groups = listOf(LibraryDateGroup(FeedTestData.february, List(200) { FeedTestData.item(it + 1L) })),
                loading = false,
                selectedColumns = 3,
            ),
        )
        var feedWidth by mutableStateOf(360.dp)
        var fontScale by mutableFloatStateOf(1f)
        var closeLabel = ""
        lateinit var controller: LibraryDetailsController

        @Composable
        fun App(platform: AppPlatform, modifier: Modifier = Modifier) {
            val scope = rememberCoroutineScope()
            val details = remember(scope) {
                LibraryDetailsController(
                    LibraryDetailsDataSource { id -> flowOf(assetDetails(FeedTestData.item(id))) },
                    scope,
                )
            }
            val state by details.state.collectAsState()
            val sections = remember(platform) { AppSections.forPlatform(platform) }
            val close = stringResource(Res.string.where_close)
            SideEffect {
                controller = details
                closeLabel = close
            }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PixroostApp(sections, platform, modifier = modifier, onEscape = { details.closeIfOpen() }) {
                    LibraryDetailsLayout(
                        state = state,
                        onOpen = details::open,
                        onClose = details::close,
                        onRetry = details::retry,
                        preview = { _, modifier -> Box(modifier.testTag("test-preview")) },
                    ) { open, selectedAssetId -> Feed(open, selectedAssetId) }
                }
            }
        }

        @Composable
        fun NarrowFeed(modifier: Modifier = Modifier) {
            PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                Box(modifier.width(feedWidth).fillMaxHeight()) { Feed({}, null) }
            }
        }

        @Composable
        private fun Feed(onOpen: (LibraryItem) -> Unit, selectedAssetId: Long?) {
            LibraryScreen(
                state = feed,
                onFilter = {},
                onLoadMore = {},
                onJumpMonth = {},
                onRetry = {},
                thumbnail = { _, modifier -> Box(modifier) },
                onOpen = onOpen,
                selectedAssetId = selectedAssetId,
                onViewport = { anchor, _ -> feed = feed.copy(anchor = anchor) },
            )
        }

        fun appendPage() {
            val first = feed.groups.single()
            feed = feed.copy(
                groups = listOf(first.copy(items = first.items + List(50) { FeedTestData.item(it + 201L) })),
            )
        }

        private fun assetDetails(item: LibraryItem) = LibraryAssetDetails(
            assetId = item.assetId,
            type = item.type,
            takenAt = item.takenAt,
            width = item.width,
            height = item.height,
            durationMillis = item.durationMillis,
            copies = emptyList(),
            previewItem = item,
        )
    }

    private companion object {
        const val GRID = "library-grid"
        const val PANEL = "where-details-panel"
        const val SHEET = "where-details-sheet"
    }
}
