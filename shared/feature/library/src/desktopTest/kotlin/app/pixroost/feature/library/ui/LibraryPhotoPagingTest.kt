package app.pixroost.feature.library.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryPhotoNeighbours
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class LibraryPhotoPagingTest {
    @Test
    fun failedNavigationHasAnIndependentRetryWithoutReloadingThePhoto() =
        runDesktopComposeUiTest(width = 412, height = 840) {
            LibraryPhotoFlowFixture(AppPlatform.Mobile).use { fixture ->
                var attempts = 0
                fixture.data.neighbours = { _, _ ->
                    attempts++
                    check(attempts > 1)
                    flowOf(LibraryPhotoNeighbours(null, FeedTestData.item(2)))
                }
                setContent { fixture.App() }
                onNodeWithTag("library-tile-1").performTouchInput { click() }
                onNodeWithTag("photo-plus").performClick()
                onNodeWithTag("photo-next").assertIsNotEnabled()
                onNodeWithTag("photo-retry-navigation").assertIsDisplayed().performClick()
                onNodeWithTag("photo-retry-navigation").assertDoesNotExist()
                onNodeWithTag("photo-fit").assertIsEnabled()
                onNodeWithTag("photo-next").assertIsEnabled().performClick()
                assertEquals(2L, runOnIdle { fixture.photo.selectedItem?.assetId })
            }
        }

    @Test
    fun focusedNextButtonRemainsUsableAcrossAReadAndFallsBackAtEnd() =
        runDesktopComposeUiTest(width = 1280, height = 820) {
            LibraryPhotoFlowFixture().use { fixture ->
                val arrivals = kotlinx.coroutines.flow.MutableSharedFlow<LibraryPhotoNeighbours>(replay = 1)
                fixture.data.neighbours = { cursor, _ ->
                    when (cursor.assetId) {
                        1L -> flowOf(LibraryPhotoNeighbours(null, FeedTestData.item(2)))
                        2L -> arrivals
                        else -> flowOf(LibraryPhotoNeighbours(FeedTestData.item(2), null))
                    }
                }
                setContent { fixture.App() }
                onNodeWithTag("library-tile-1").performTouchInput { click() }
                val next = onNodeWithTag("photo-next")
                next.performSemanticsAction(SemanticsActions.RequestFocus)
                next.assertIsFocused().performClick()
                next.assertIsNotEnabled()
                runOnIdle { arrivals.tryEmit(LibraryPhotoNeighbours(FeedTestData.item(1), FeedTestData.item(3))) }
                next.assertIsEnabled().assertIsFocused().performClick()
                next.assertIsNotEnabled()
                onNodeWithTag("library-photo-close").assertIsFocused().performKeyInput { pressKey(Key.DirectionLeft) }
                assertEquals(2L, runOnIdle { fixture.photo.selectedItem?.assetId })
            }
        }

    @Test
    fun onlySingleHorizontalFitSwipesTurnOnePage() = runDesktopComposeUiTest(width = 360, height = 750) {
        LibraryPhotoFlowFixture(AppPlatform.Mobile).use { fixture ->
            setContent { fixture.App() }
            onNodeWithTag("library-tile-1").performTouchInput { click() }
            val image = onNodeWithTag("library-photo-image")
            onNodeWithTag("photo-previous").assertIsNotEnabled()
            image.performTouchInput { swipeRight() }
            image.performTouchInput { swipe(center, center + Offset(-40f, 0f)) }
            image.performTouchInput { swipe(center, center + Offset(-100f, 130f)) }
            image.performTouchInput {
                down(0, center)
                down(1, center + Offset(0f, 30f))
                up(1)
                moveTo(0, center - Offset(110f, 0f))
                up(0)
            }
            assertEquals(1L, runOnIdle { fixture.photo.selectedItem?.assetId })
            image.performTouchInput { swipeLeft() }
            assertEquals(2L, runOnIdle { fixture.photo.selectedItem?.assetId })
            image.performTouchInput { doubleClick() }
            image.performTouchInput { swipeRight() }
            onNodeWithTag("photo-fit").assertIsEnabled()
            assertEquals(2L, runOnIdle { fixture.photo.selectedItem?.assetId })
            onNodeWithTag("photo-previous").performClick()
            onNodeWithTag("photo-fit").assertIsNotEnabled()
            assertEquals(1L, runOnIdle { fixture.photo.selectedItem?.assetId })
        }
    }

    @Test
    fun arrowsPanWhenZoomedAndPagingRestoresTheNewTile() = runDesktopComposeUiTest(width = 1280, height = 820) {
        LibraryPhotoFlowFixture().use { fixture ->
            fixture.data.neighbours = { cursor, _ ->
                flowOf(
                    if (cursor.assetId == 1L) {
                        LibraryPhotoNeighbours(null, FeedTestData.item(200))
                    } else {
                        LibraryPhotoNeighbours(FeedTestData.item(1), null)
                    },
                )
            }
            setContent { fixture.App() }
            onNodeWithTag("library-tile-1").performTouchInput { click() }
            val close = onNodeWithTag("library-photo-close")
            close.performKeyInput { pressKey(Key.Equals) }
            close.performKeyInput { pressKey(Key.DirectionRight) }
            assertEquals(1L, runOnIdle { fixture.photo.selectedItem?.assetId })
            close.performKeyInput { pressKey(Key.Zero) }
            close.performKeyInput { pressKey(Key.DirectionRight) }
            onNodeWithTag("photo-next").assertIsNotEnabled()
            onNodeWithTag("library-photo-where").performClick()
            assertEquals(200L, runOnIdle { fixture.details.selectedItem?.assetId })
            onNodeWithTag("where-details-panel").performKeyInput { pressKey(Key.Escape) }
            onNodeWithTag("library-photo-where").performKeyInput { pressKey(Key.Escape) }
            onNodeWithTag("library-tile-200").assertIsDisplayed().assertIsFocused()
        }
    }

    @Test
    fun navigationSurvivesMissingFilesButNotLossOfAccess() = runDesktopComposeUiTest(width = 412, height = 840) {
        LibraryPhotoFlowFixture(AppPlatform.Mobile).use { fixture ->
            setContent { fixture.App() }
            onNodeWithTag("library-tile-1").performTouchInput { click() }
            runOnIdle { fixture.originalPresent.value = false }
            onNodeWithTag("library-photo-image").assertDoesNotExist()
            onNodeWithTag("photo-plus").assertIsNotEnabled()
            onNodeWithTag("photo-next").assertIsEnabled().performClick()
            assertEquals(2L, runOnIdle { fixture.photo.selectedItem?.assetId })
            runOnIdle { fixture.originalPresent.value = true }
            onNodeWithTag("library-photo-image").assertIsDisplayed()
            runOnIdle { fixture.blocked = true }
            onNodeWithTag("photo-next").assertDoesNotExist()
            onNodeWithTag("library-photo-image").assertDoesNotExist()
            assertNull(runOnIdle { fixture.photo.image })
            assertNull(runOnIdle { fixture.photo.original })
            runOnIdle { fixture.blocked = false }
            onNodeWithTag("library-photo-image").assertIsDisplayed()
            onNodeWithTag("photo-previous").assertIsEnabled()
        }
    }

    @Test
    fun closeBeforeNextWindowArrivesRestoresFocusAndAllowsReturnToLatest() =
        runDesktopComposeUiTest(width = 1280, height = 820) {
            LibraryPhotoFlowFixture().use { fixture ->
                fixture.liveFeed = true
                val gate = CompletableDeferred<Unit>()
                fixture.data.readPage = { cursor, query ->
                    assertEquals(LibraryFilter.All, query.filter)
                    if (cursor == null) {
                        FeedTestData.page(null, 1)
                    } else {
                        gate.await()
                        FeedTestData.page(null, 2)
                    }
                }
                setContent { fixture.App() }
                onNodeWithTag("library-tile-1").performTouchInput { click() }
                onNodeWithTag("photo-next").performClick()
                onNodeWithTag("library-photo-close").performClick()
                runOnIdle { gate.complete(Unit) }
                onNodeWithTag("library-tile-2").assertIsDisplayed().assertIsFocused()
                runOnIdle { fixture.feedController.selectFilter(LibraryFilter.All) }
                onNodeWithTag("library-tile-1").assertIsDisplayed()
            }
        }
}
