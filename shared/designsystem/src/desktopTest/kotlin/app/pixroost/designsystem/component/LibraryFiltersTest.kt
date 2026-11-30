package app.pixroost.designsystem.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.pixroost.designsystem.catalog.ScreenshotConstants
import app.pixroost.designsystem.resources.Res
import app.pixroost.designsystem.resources.library_filter_all
import app.pixroost.designsystem.resources.library_filter_all_places
import app.pixroost.designsystem.resources.library_filter_place
import app.pixroost.designsystem.resources.library_filter_videos
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.designsystem.ui.component.LibraryFilters
import app.pixroost.designsystem.ui.model.LibraryFilter
import app.pixroost.designsystem.ui.model.LibrarySourceOption
import io.github.takahirom.roborazzi.captureRoboImage
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LibraryFiltersTest {
    @Test
    fun `place selection replaces videos and All clears the place`() = runDesktopComposeUiTest {
        var current: LibraryFilter = LibraryFilter.Videos
        var allLabel = ""
        var allPlacesLabel = ""
        var placeLabel = ""
        setContent {
            var selected by remember { mutableStateOf(current) }
            allLabel = stringResource(Res.string.library_filter_all)
            allPlacesLabel = stringResource(Res.string.library_filter_all_places)
            placeLabel = stringResource(Res.string.library_filter_place)
            PixroostTheme(formFactor = PixroostFormFactor.Desktop) {
                LibraryFilters(
                    selected,
                    {
                        selected = it
                        current = it
                    },
                    listOf(
                        LibrarySourceOption("disk", "Yandex Disk", 42),
                        LibrarySourceOption("drive", "OneDrive", 17),
                    ),
                    totalCount = 50,
                )
            }
        }
        onNodeWithText(placeLabel).performClick()
        onNodeWithText("42").assertExists()
        onNodeWithText("17").assertExists()
        onNodeWithText("50").assertExists()
        onNodeWithText("Yandex Disk").performClick()
        runOnIdle { assertEquals(LibraryFilter.AtSource("disk"), current) }
        onNodeWithText("Yandex Disk").assertIsSelected()
        onNodeWithText("Yandex Disk").performClick()
        onNode(
            hasText("Yandex Disk") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
        ).assertIsSelected()
        onNodeWithText("OneDrive").performClick()
        runOnIdle { assertEquals(LibraryFilter.AtSource("drive"), current) }
        onNodeWithText("OneDrive").performClick()
        onNodeWithText(allPlacesLabel).performClick()
        runOnIdle { assertEquals(LibraryFilter.All, current) }
        onNodeWithText(allLabel).performClick()
        runOnIdle { assertEquals(LibraryFilter.All, current) }
        onNodeWithText(allLabel).assertIsSelected()
    }

    @Test
    fun `an open place menu closes when sources disappear and stays closed when they return`() =
        runDesktopComposeUiTest {
            var options by mutableStateOf(listOf(LibrarySourceOption("disk", "Yandex Disk", 42)))
            var placeLabel = ""
            setContent {
                placeLabel = stringResource(Res.string.library_filter_place)
                PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                    LibraryFilters(LibraryFilter.All, {}, options, totalCount = 42)
                }
            }
            onNodeWithText(placeLabel).performClick()
            onNode(isPopup()).captureRoboImage("${ScreenshotConstants.GOLDEN_DIR}/library_place_menu_light.png")
            runOnIdle { options = emptyList() }
            onNode(isPopup()).assertDoesNotExist()
            onNodeWithText(placeLabel).assertIsNotEnabled()
            runOnIdle { options = listOf(LibrarySourceOption("disk", "Yandex Disk", 42)) }
            onNode(isPopup()).assertDoesNotExist()
        }

    @Test
    fun `keyboard opens the place menu and selects a source`() = runDesktopComposeUiTest {
        var current: LibraryFilter = LibraryFilter.All
        var placeLabel = ""
        setContent {
            placeLabel = stringResource(Res.string.library_filter_place)
            PixroostTheme(formFactor = PixroostFormFactor.Desktop) {
                LibraryFilters(
                    current,
                    { current = it },
                    listOf(LibrarySourceOption("disk", "Yandex Disk", 42)),
                    totalCount = 42,
                )
            }
        }
        onRoot().performKeyInput {
            pressKey(Key.Tab)
            pressKey(Key.Tab)
        }
        onNodeWithText(placeLabel).assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        onNode(isPopup()).performKeyInput {
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionDown)
            pressKey(Key.Enter)
        }
        runOnIdle { assertEquals(LibraryFilter.AtSource("disk"), current) }
    }

    @Test
    fun `indexing can disable videos without disabling other filters`() = runDesktopComposeUiTest {
        var calls = 0
        var videosLabel = ""
        setContent {
            videosLabel = stringResource(Res.string.library_filter_videos)
            PixroostTheme(formFactor = PixroostFormFactor.Desktop) {
                LibraryFilters(LibraryFilter.All, { calls++ }, emptyList(), totalCount = 0, videosEnabled = false)
            }
        }
        onNodeWithText(videosLabel).assertIsNotEnabled().performClick()
        runOnIdle { assertEquals(0, calls) }
    }
}
