package app.pixroost.feature.library.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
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
import app.pixroost.feature.library.resources.feed_retry
import app.pixroost.feature.library.resources.where_close
import app.pixroost.feature.library.resources.where_read_error
import app.pixroost.feature.library.ui.model.LibraryDetailsState
import app.pixroost.library.domain.model.LibraryAssetDetails
import app.pixroost.library.domain.model.LibraryCopyAvailability
import app.pixroost.library.domain.model.LibraryCopyDetails
import app.pixroost.library.domain.model.LibraryCopyQuality
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.sources.api.domain.model.SourceKind
import kotlinx.coroutines.flow.flow
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LibraryDetailsLayoutTest {
    @Test
    fun `phone opens a sheet from a scrolled feed and closes at the same visible asset`() =
        runDesktopComposeUiTest(width = 360, height = 700) {
            var state by mutableStateOf(LibraryDetailsState())
            var closeLabel = ""
            setContent {
                val close = stringResource(Res.string.where_close)
                SideEffect { closeLabel = close }
                PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                    LibraryDetailsLayout(
                        state = state,
                        onOpen = { state = opened(it) },
                        onClose = { state = LibraryDetailsState() },
                        onRetry = {},
                        preview = { _, modifier -> Box(modifier.testTag(PREVIEW)) },
                    ) { open, _ ->
                        LazyColumn(Modifier.fillMaxSize().testTag(FEED)) {
                            items(80, key = { it }) { index ->
                                val item = FeedTestData.item(index + 1L)
                                Text(
                                    text = item.assetId.toString(),
                                    modifier = Modifier.fillMaxWidth().height(64.dp)
                                        .testTag("feed-asset-${item.assetId}").clickable { open(item) },
                                )
                            }
                        }
                    }
                }
            }

            val anchorIndex = 35
            onNodeWithTag(FEED).performScrollToIndex(anchorIndex)
            val anchor = onNodeWithTag("feed-asset-${anchorIndex + 1}")
            val before = anchor.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
            anchor.performTouchInput { click() }
            waitForIdle()
            onNodeWithTag(SHEET).assertIsDisplayed()
            onNodeWithTag(PREVIEW).assertIsDisplayed()
            onNodeWithTag(PANEL).assertDoesNotExist()
            onNodeWithContentDescription(runOnIdle { closeLabel }).performClick()
            waitForIdle()

            onNodeWithTag(SHEET).assertDoesNotExist()
            val after = anchor.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
            assertEquals(before, after, absoluteTolerance = 1f)
        }

    @Test
    fun `tablet switches to a sheet when the large text rail narrows its feed body`() =
        runDesktopComposeUiTest(width = 840, height = 700) {
            val item = FeedTestData.item(9)
            val sections = AppSections.forPlatform(AppPlatform.Mobile)
            var state by mutableStateOf(LibraryDetailsState())
            var fontScale by mutableFloatStateOf(1f)
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    PixroostApp(sections, AppPlatform.Mobile) {
                        LibraryDetailsLayout(
                            state = state,
                            onOpen = { state = opened(it) },
                            onClose = { state = LibraryDetailsState() },
                            onRetry = {},
                            preview = { _, modifier -> Box(modifier.testTag(PREVIEW)) },
                        ) { open, _ -> FeedItem(item, open) }
                    }
                }
            }

            onNodeWithTag(OPEN_ITEM).performClick()
            onNodeWithTag(PANEL).assertIsDisplayed()
            runOnIdle { fontScale = 2f }
            waitForIdle()

            onNodeWithTag(PANEL).assertDoesNotExist()
            onNodeWithTag(SHEET).assertIsDisplayed()
            onNodeWithTag(PREVIEW).assertIsDisplayed()
        }

    @Test
    fun `desktop shows a right pane and retry reloads read-only details through the controller`() =
        runDesktopComposeUiTest(width = 1280, height = 720) {
            val item = FeedTestData.item(12)
            var reads = 0
            val data = LibraryDetailsDataSource { assetId ->
                flow {
                    assertEquals(item.assetId, assetId)
                    if (++reads == 1) error("Fixture read failed")
                    emit(details(item))
                }
            }
            var retryLabel = ""
            var errorLabel = ""
            setContent {
                val scope = rememberCoroutineScope()
                val controller = remember(scope) { LibraryDetailsController(data, scope) }
                val state by controller.state.collectAsState()
                val retry = stringResource(Res.string.feed_retry)
                val readError = stringResource(Res.string.where_read_error)
                SideEffect {
                    retryLabel = retry
                    errorLabel = readError
                }
                PixroostTheme(formFactor = PixroostFormFactor.Desktop) {
                    LibraryDetailsLayout(
                        state = state,
                        onOpen = controller::open,
                        onClose = controller::close,
                        onRetry = controller::retry,
                        preview = { _, modifier -> Box(modifier.testTag(PREVIEW)) },
                    ) { open, _ -> FeedItem(item, open) }
                }
            }

            val feed = onNodeWithTag(FEED)
            val feedRight = feed.fetchSemanticsNode().boundsInRoot.right
            onNodeWithTag(OPEN_ITEM).performClick()
            val pane = onNodeWithTag(PANEL).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertEquals(feedRight, pane.right, absoluteTolerance = 1f)
            assertTrue(feed.fetchSemanticsNode().boundsInRoot.right <= pane.left)
            onNodeWithTag(SHEET).assertDoesNotExist()
            val error = onNodeWithText(runOnIdle { errorLabel }).assertIsDisplayed()
            val retry = onNodeWithText(runOnIdle { retryLabel }).assertIsDisplayed()
            val paneActions = onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(PANEL)))
            paneActions.assertCountEquals(2)

            retry.performClick()
            waitForIdle()

            runOnIdle { assertEquals(2, reads) }
            error.assertDoesNotExist()
            retry.assertDoesNotExist()
            onNodeWithTag(PREVIEW).assertIsDisplayed()
            onNodeWithText(COPY_SOURCE).assertIsDisplayed()
            paneActions.assertCountEquals(1)
        }

    @Composable
    private fun FeedItem(item: LibraryItem, onOpen: (LibraryItem) -> Unit) {
        Box(Modifier.fillMaxSize().testTag(FEED)) {
            Text(item.assetId.toString(), Modifier.testTag(OPEN_ITEM).clickable { onOpen(item) })
        }
    }

    private fun opened(item: LibraryItem) = LibraryDetailsState(selectedItem = item, details = details(item))

    private fun details(item: LibraryItem) = LibraryAssetDetails(
        assetId = item.assetId,
        type = item.type,
        takenAt = item.takenAt,
        width = item.width,
        height = item.height,
        durationMillis = item.durationMillis,
        copies = listOf(
            LibraryCopyDetails(
                instanceId = item.assetId,
                sourceId = item.bestCopy.sourceId,
                sourceKind = SourceKind.LOCAL_FOLDER,
                sourceTitle = COPY_SOURCE,
                fileName = "photo.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 1024L,
                quality = LibraryCopyQuality.Original,
                availability = LibraryCopyAvailability.Available,
            ),
        ),
        previewItem = item,
    )

    private companion object {
        const val FEED = "test-details-feed"
        const val OPEN_ITEM = "test-details-open-item"
        const val PREVIEW = "test-details-preview"
        const val SHEET = "where-details-sheet"
        const val PANEL = "where-details-panel"
        const val COPY_SOURCE = "Fixture folder"
    }
}
