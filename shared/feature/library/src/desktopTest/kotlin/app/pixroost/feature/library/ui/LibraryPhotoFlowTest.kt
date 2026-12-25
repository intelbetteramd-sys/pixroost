package app.pixroost.feature.library.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.core.result.NotFoundError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class LibraryPhotoFlowTest {
    @Test
    fun pinchAndWheelZoomWithoutActivatingTheFeed() = runDesktopComposeUiTest(width = 412, height = 850) {
        LibraryPhotoFlowFixture(AppPlatform.Mobile).use { fixture ->
            setContent { fixture.App() }
            onNodeWithTag("library-tile-1").performTouchInput { click() }
            val image = onNodeWithTag("library-photo-image")
            val description = image.fetchSemanticsNode().config[SemanticsProperties.StateDescription]
            assertEquals("100%", description.substringAfterLast(' '))
            image.performTouchInput {
                pinch(
                    center - Offset(30f, 0f),
                    center - Offset(100f, 0f),
                    center + Offset(30f, 0f),
                    center + Offset(100f, 0f),
                )
            }
            onNodeWithTag("photo-fit").assertIsEnabled().performClick()
            onNodeWithTag("photo-minus").assertIsNotEnabled()
            image.performMouseInput {
                moveTo(center)
                scroll(-1f)
            }
            onNodeWithTag("photo-minus").assertIsEnabled()
            assertEquals(1L, runOnIdle { fixture.photo.selectedItem?.assetId })
        }
    }

    @Test
    fun zoomUsesRealTouchAndKeyboardAndResetsWhenReopened() = runDesktopComposeUiTest(width = 1280, height = 820) {
        LibraryPhotoFlowFixture().use { fixture ->
            setContent { fixture.App() }
            onNodeWithTag("library-tile-1").performTouchInput { click() }
            onNodeWithTag("photo-fit").assertIsNotEnabled()
            onNodeWithTag("library-photo-image").performTouchInput { doubleClick() }
            onNodeWithTag("photo-fit").assertIsEnabled()
            repeat(2) { onNodeWithTag("library-photo-close").performKeyInput { pressKey(Key.Equals) } }
            onNodeWithTag("photo-plus").assertIsNotEnabled()
            onNodeWithTag("library-photo-where").performClick()
            onNodeWithTag("where-details-panel").performKeyInput { pressKey(Key.Escape) }
            onNodeWithTag("photo-plus").assertIsNotEnabled()
            onNodeWithTag("library-photo-where").performKeyInput { pressKey(Key.Zero) }
            onNodeWithTag("photo-minus").assertIsNotEnabled()
            onNodeWithTag("photo-plus").performClick()
            onNodeWithTag("library-photo-close").performClick()
            onNodeWithTag("library-tile-1").performTouchInput { click() }
            onNodeWithTag("photo-fit").assertIsNotEnabled()
        }
    }

    @Test
    fun `immersive photo closes its inspector first and restores the scrolled feed with focus`() =
        runDesktopComposeUiTest(width = 1280, height = 820) {
            LibraryPhotoFlowFixture().use { fixture ->
                setContent { fixture.App() }
                onNodeWithTag("library-grid").performScrollToIndex(44)
                val before = runOnIdle { assertNotNull(fixture.feed.anchor) }
                val tile = "library-tile-${before.cursor.assetId}"
                onNodeWithTag(tile).performTouchInput { click() }
                onNodeWithTag("library-photo").assertIsDisplayed()
                onNodeWithTag("nav-item-storages").assertDoesNotExist()
                onNodeWithTag("library-photo-image").performTouchInput { click() }
                assertEquals(before.cursor.assetId, runOnIdle { fixture.photo.selectedItem?.assetId })
                onNodeWithTag("library-photo-where").performClick()
                onNodeWithTag("where-details-panel").assertIsDisplayed()
                onNodeWithTag("where-details-panel").performKeyInput { pressKey(Key.Escape) }
                onNodeWithTag("where-details-panel").assertDoesNotExist()
                onNodeWithTag("library-photo-where").assertIsFocused()
                    .performKeyInput { pressKey(Key.Escape) }
                onNodeWithTag("library-photo").assertDoesNotExist()
                onNodeWithTag(tile).assertIsDisplayed().assertIsFocused()
                assertEquals(before.cursor.assetId, runOnIdle { fixture.feed.anchor?.cursor?.assetId })
            }
        }

    @Test
    fun `closing a photo with an open inspector removes both overlays at large text`() =
        runDesktopComposeUiTest(width = 1280, height = 820) {
            LibraryPhotoFlowFixture().use { fixture ->
                setContent { fixture.App() }
                onNodeWithTag("library-grid").performScrollToIndex(44)
                val id = runOnIdle { assertNotNull(fixture.feed.anchor).cursor.assetId }
                onNodeWithTag("library-tile-$id").performTouchInput { click() }
                runOnIdle { fixture.fontScale = 2f }
                onNodeWithTag("library-photo-where").performClick()
                onNodeWithTag("where-details-panel").assertIsDisplayed()
                onNodeWithTag("library-photo-close").performClick()
                assertNull(runOnIdle { fixture.photo.selectedItem })
                assertNull(runOnIdle { fixture.details.selectedItem })
                onNodeWithTag("library-photo").assertDoesNotExist()
                onNodeWithTag("library-tile-$id").assertIsDisplayed()
            }
        }

    @Test
    fun `phone controls remain reachable with a long filename at two hundred percent text`() =
        runDesktopComposeUiTest(width = 360, height = 700) {
            LibraryPhotoFlowFixture(AppPlatform.Mobile).use { fixture ->
                fixture.fontScale = 2f
                fixture.fileName.value = "Длинное имя фотографии из галереи ".repeat(12) + ".jpg"
                setContent { fixture.App() }
                onNodeWithTag("library-grid").performScrollToIndex(44)
                val id = runOnIdle { assertNotNull(fixture.feed.anchor).cursor.assetId }
                onNodeWithTag("library-tile-$id").performTouchInput { click() }
                onNodeWithTag("library-photo-where").performScrollTo().assertIsDisplayed().performClick()
                onNodeWithTag("where-details-sheet").assertIsDisplayed()
                onNode(hasClickAction() and hasAnyAncestor(hasTestTag("where-details-sheet")))
                    .assertIsFocused().performKeyInput { pressKey(Key.Escape) }
                onNodeWithTag("library-photo-where").assertIsFocused().performKeyInput { pressKey(Key.Escape) }
                onNodeWithTag("library-photo").assertDoesNotExist()
                onNodeWithTag("library-tile-$id").assertIsDisplayed().assertIsFocused()
            }
        }

    @Test
    fun `opening another photo dismisses the previous standalone copy inspector`() =
        runDesktopComposeUiTest(width = 1280, height = 820) {
            LibraryPhotoFlowFixture().use { fixture ->
                setContent { fixture.App() }
                onNodeWithTag("library-grid").performScrollToIndex(44)
                runOnIdle { fixture.detailsController.open(FeedTestData.item(9)) }
                onNodeWithTag("where-details-panel").assertIsDisplayed()
                val id = runOnIdle { assertNotNull(fixture.feed.anchor).cursor.assetId }
                onNodeWithTag("library-tile-$id").performTouchInput { click() }
                onNodeWithTag("library-photo").assertIsDisplayed()
                assertNull(runOnIdle { fixture.details.selectedItem })
                assertEquals(id, runOnIdle { fixture.photo.selectedItem?.assetId })
                onNodeWithTag("where-details-panel").assertDoesNotExist()
            }
        }

    @Test
    fun `a missing original closes safely onto the empty feed`() = runDesktopComposeUiTest(width = 1280, height = 820) {
        LibraryPhotoFlowFixture().use { fixture ->
            setContent { fixture.App() }
            onNodeWithTag("library-tile-1").performTouchInput { click() }
            onNodeWithTag("library-photo-image").assertIsDisplayed()
            runOnIdle {
                fixture.feed = fixture.feed.copy(groups = emptyList(), totalCount = 0)
                fixture.originalPresent.value = false
            }
            onNodeWithTag("library-photo-image").assertDoesNotExist()
            assertIs<NotFoundError>(runOnIdle { fixture.photo.error })
            onNodeWithTag("library-photo-close").performClick()
            onNodeWithTag("library-photo").assertDoesNotExist()
            onNodeWithTag("library-grid").assertIsDisplayed().assertIsFocused()
        }
    }
}
