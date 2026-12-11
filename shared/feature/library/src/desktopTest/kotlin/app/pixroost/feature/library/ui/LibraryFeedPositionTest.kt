package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.library.domain.model.LibraryCursor
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LibraryFeedPositionTest {
    @Test
    fun `a full inserted page retains the visible asset and pixel offset`() = assertInsertionRetainsViewport(false)

    @Test
    fun `returning after a full inserted page restores asset identity and pixel offset`() =
        assertInsertionRetainsViewport(true)

    @Test
    fun `a visible date header retains the media row below it after insertion`() =
        assertInsertionRetainsViewport(switchSection = false, dateHeader = true)

    private fun assertInsertionRetainsViewport(switchSection: Boolean, dateHeader: Boolean = false) = runComposeUiTest {
        val day = FeedTestData.february
        var newest = 300L
        val data = FakeLibraryFeedDataSource().apply {
            readPage = { after, _ ->
                val first = after?.assetId?.minus(1) ?: newest
                val ids = LongArray(100) { first - it }
                FeedTestData.page(day, *ids, next = LibraryCursor(null, ids.last()))
            }
        }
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
        onNode(hasScrollToIndexAction()).performScrollToIndex(if (dateHeader) 1 else 42)
        if (!dateHeader) {
            onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
        }
        val anchor = runOnIdle { assertNotNull(controller.state.value.anchor) }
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
            check(data.invalidations.tryEmit(Unit))
        }
        waitUntil {
            controller.state.value.groups.firstOrNull()?.items?.firstOrNull()?.assetId == anchor.cursor.assetId
        }
        runOnIdle { visible = true }
        val after = onNodeWithTag(tag, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        assertEquals(before, after, absoluteTolerance = 1f)
        runOnIdle { assertEquals(anchor, controller.state.value.anchor) }
    }
}
