package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.ui.component.LibraryViewportEffect
import app.pixroost.feature.library.ui.component.LibraryViewportIndex
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryTimelineEntry
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LibraryFeedPositionTest {
    @Test
    fun layoutChangeUsesTheVisibleKeyInsteadOfAnOldIndex() = runComposeUiTest {
        lateinit var grid: LazyGridState
        setContent {
            grid = rememberLazyGridState(initialFirstVisibleItemIndex = 38)
            LazyVerticalGrid(GridCells.Fixed(1), Modifier.size(100.dp), state = grid) {
                items(102, key = { 302L - it }) {
                    Spacer(Modifier.size(50.dp))
                }
            }
        }
        runOnIdle {
            assertEquals(264L, grid.layoutInfo.visibleItemsInfo.first().key)
            val rebased = FeedTestData.page(null, *LongArray(100) { 264L - it })
            assertEquals(264L, LibraryViewportIndex(rebased.groups).anchorAt(grid)?.cursor?.assetId)
            val removed = FeedTestData.page(null, *LongArray(100) { 200L - it })
            assertNull(LibraryViewportIndex(removed.groups).anchorAt(grid))
        }
    }

    @Test
    fun `newer button reads the adjacent page and keeps older photos reachable`() = runComposeUiTest {
        val data = pagedFeed(null) { 600L }.apply {
            readNewer = { before, _ ->
                val first = before.assetId + 100
                FeedTestData.page(null, *LongArray(100) { first - it })
            }
        }
        lateinit var feed: LibraryFeedController
        setContent {
            val scope = rememberCoroutineScope()
            val controller = remember(scope) { LibraryFeedController(data, scope, TimeZone.UTC) }
            SideEffect { feed = controller }
            PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                Box(Modifier.size(360.dp, 600.dp)) {
                    LibraryFeedRoute(
                        controller,
                        thumbnail = { item, modifier -> Spacer(modifier.testTag("media-${item.assetId}")) },
                        windowWidthDp = 360.dp,
                    )
                }
            }
        }
        repeat(3) {
            runOnIdle { feed.loadMore() }
            waitForIdle()
        }
        val newer = onNodeWithTag("library-newer")
        newer.assertIsDisplayed().performSemanticsAction(SemanticsActions.RequestFocus)
        newer.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        newer.assertDoesNotExist()
        onNodeWithTag("media-600", useUnmergedTree = true).assertIsDisplayed()
        runOnIdle {
            assertEquals(300, feed.state.value.groups.single().items.size)
            assertTrue(feed.state.value.hasMore)
        }
    }

    @Test
    fun `a very tall grid waits for an explicit action before discarding visible items`() =
        runDesktopComposeUiTest(width = 3840, height = 2160) {
            val data = pagedFeed(null) { 600L }
            lateinit var feed: LibraryFeedController
            setContent {
                val scope = rememberCoroutineScope()
                feed = remember(scope) { LibraryFeedController(data, scope, TimeZone.UTC) }
                PixroostTheme(formFactor = PixroostFormFactor.Desktop) {
                    LibraryFeedRoute(
                        feed,
                        thumbnail = { item, modifier -> Spacer(modifier.testTag("media-${item.assetId}")) },
                    )
                }
            }
            onNodeWithTag("library-older").assertIsDisplayed()
            onNodeWithTag("media-600", useUnmergedTree = true).assertIsDisplayed()
            runOnIdle { assertEquals(3, data.pageCalls.size) }
            onNodeWithTag("library-older").performClick()
            onNodeWithTag("media-500", useUnmergedTree = true).assertIsDisplayed()
            runOnIdle { assertEquals(4, data.pageCalls.size) }
        }

    @Test
    fun identicalGroupsStillReportTheNewWindowVersion() = runComposeUiTest {
        var feed by mutableStateOf(LibraryFeedState(windowVersion = 7))
        val reports = mutableListOf<Long>()
        setContent {
            LibraryViewportEffect(
                state = feed,
                grid = rememberLazyGridState(),
                onViewport = { _, version -> reports.add(version) },
            )
        }
        runOnIdle {
            assertEquals(listOf(7L), reports)
            feed = feed.copy(windowVersion = 8)
        }
        runOnIdle { assertEquals(listOf(7L, 8L), reports) }
    }

    @Test
    fun `a full inserted page retains the visible asset and pixel offset`() = assertInsertionRetainsViewport(false)

    @Test
    fun `returning after a full inserted page restores asset identity and pixel offset`() =
        assertInsertionRetainsViewport(true)

    @Test
    fun `a visible date header retains the media row below it after insertion`() =
        assertInsertionRetainsViewport(switchSection = false, dateHeader = true)

    private fun assertInsertionRetainsViewport(switchSection: Boolean, dateHeader: Boolean = false) = runComposeUiTest {
        val day = if (switchSection) null else FeedTestData.february
        var newest = 300L
        val data = pagedFeed(day) { newest }
        var visible by mutableStateOf(true)
        lateinit var feed: LibraryFeedController
        setContent {
            val scope = rememberCoroutineScope()
            val controller = remember(scope) { LibraryFeedController(data, scope, TimeZone.UTC) }
            val sectionState = rememberSaveableStateHolder()
            SideEffect { feed = controller }
            PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                if (visible) {
                    sectionState.SaveableStateProvider("feed") {
                        Box(Modifier.size(320.dp, 440.dp)) {
                            LibraryFeedRoute(
                                controller = controller,
                                thumbnail = { item, modifier -> Spacer(modifier.testTag("media-${item.assetId}")) },
                                windowWidthDp = 320.dp,
                            )
                        }
                    }
                }
            }
        }
        val controller = runOnIdle { feed }
        waitUntil { controller.state.value.groups.isNotEmpty() }
        scrollToAnchor(dateHeader)
        val previous = runOnIdle { controller.state.value }
        val anchor = assertNotNull(previous.anchor)
        if (dateHeader) assertTrue(anchor.scrollOffset < 0)
        val tag = "media-${anchor.cursor.assetId}"
        val before = onNodeWithTag(tag, useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top

        if (switchSection) {
            runOnIdle { visible = false }
            onNodeWithTag(tag, useUnmergedTree = true).assertDoesNotExist()
        }
        runOnIdle {
            newest = 400L
            data.timeline = listOf(LibraryTimelineEntry(day, newest, LibraryCursor(null, newest)))
            check(data.invalidations.tryEmit(Unit))
        }
        waitUntil {
            controller.state.value.groups.firstOrNull()?.items?.firstOrNull()?.assetId == anchor.cursor.assetId
        }
        if (switchSection) {
            runOnIdle { controller.updateViewport(null, previous.windowVersion) }
        }
        runOnIdle { visible = true }
        val after = onNodeWithTag(tag, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        assertEquals(before, after, absoluteTolerance = 1f)
        runOnIdle { assertEquals(anchor, controller.state.value.anchor) }

        val rebased = runOnIdle { controller.state.value }
        returnToLatest(controller)
        runOnIdle { controller.updateViewport(anchor, rebased.windowVersion) }
        runOnIdle { assertEquals(null, controller.state.value.anchor) }
    }

    private fun pagedFeed(day: LocalDate?, newest: () -> Long) = FakeLibraryFeedDataSource().apply {
        timeline = listOf(LibraryTimelineEntry(day, newest(), LibraryCursor(null, newest())))
        readPage = { after, _ ->
            val first = after?.assetId?.minus(1) ?: newest()
            val ids = LongArray(100) { first - it }
            FeedTestData.page(day, *ids, next = LibraryCursor(null, ids.last()))
        }
    }

    private fun ComposeUiTest.scrollToAnchor(dateHeader: Boolean) {
        onNode(hasScrollToIndexAction()).performScrollToIndex(if (dateHeader) 1 else 42)
        if (!dateHeader) {
            onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
        }
    }

    private fun ComposeUiTest.returnToLatest(controller: LibraryFeedController) {
        onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        val latest = onNodeWithTag("library-to-latest")
        latest.assertIsDisplayed().performSemanticsAction(SemanticsActions.RequestFocus)
        latest.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        waitUntil { controller.state.value.groups.firstOrNull()?.items?.firstOrNull()?.assetId == 400L }
        latest.assertDoesNotExist()
        onNodeWithTag("media-400", useUnmergedTree = true).assertIsDisplayed()
        runOnIdle { assertEquals(null, controller.state.value.anchor) }
    }
}
