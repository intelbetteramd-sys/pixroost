package app.pixroost.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.navigation.NavigationState
import app.pixroost.app.ui.component.AppNavigationHost
import kotlin.test.Test
import kotlin.test.assertNotSame
import kotlin.test.assertSame

@OptIn(ExperimentalTestApi::class)
class AppNavigationHostTest {
    @Test
    fun `desktop section restores text scroll and ViewModel after switching`() = runComposeUiTest {
        val sections = AppSections.forPlatform(AppPlatform.Desktop)
        val viewModels = mutableMapOf<AppDestination, SectionViewModel>()
        setContent {
            PixroostApp(sections, AppPlatform.Desktop) { destination ->
                val model = viewModel { SectionViewModel() }
                SideEffect { viewModels[destination] = model }
                SectionContent(destination)
            }
        }

        val feed = AppDestination.Feed
        val archive = AppDestination.Archive
        val settings = AppDestination.Settings
        val feedModel = runOnIdle { viewModels.getValue(feed) }
        onNodeWithTag(inputTag(feed)).performTextInput("Trip photos")
        onNodeWithTag(LIST_TAG).performScrollToIndex(SCROLLED_ROW)
        onNodeWithTag(rowTag(SCROLLED_ROW)).assertIsDisplayed()

        onNodeWithTag(NavigationTestTags.item(archive)).performClick()
        onNodeWithTag(inputTag(feed)).assertDoesNotExist()
        onNodeWithTag(rowTag(0)).assertIsDisplayed()
        onNodeWithTag(NavigationTestTags.item(settings)).performClick()
        onNodeWithTag(inputTag(settings)).assertIsDisplayed()
        onNodeWithTag(NavigationTestTags.item(feed)).performClick()

        onNodeWithTag(inputTag(feed)).assertTextEquals("Trip photos")
        onNodeWithTag(rowTag(SCROLLED_ROW)).assertIsDisplayed()
        onNodeWithTag(rowTag(0)).assertDoesNotExist()
        runOnIdle {
            assertNotSame(feedModel, viewModels.getValue(archive))
            assertSame(feedModel, viewModels.getValue(feed))
        }
    }

    @Test
    fun `mobile section restores text after settings and after leaving its stack`() = runComposeUiTest {
        val sections = AppSections.forPlatform(AppPlatform.Mobile)
        val navigation = NavigationState(sections, AppDestination.Cleanup)
        setContent {
            val stack by navigation.backStack.collectAsState()
            AppNavigationHost(sections, stack, onBack = { navigation.back() }) { SectionContent(it) }
        }

        val cleanup = AppDestination.Cleanup
        val settings = AppDestination.Settings
        onNodeWithTag(inputTag(cleanup)).performTextInput("Keep this")
        runOnIdle { navigation.navigateTo(settings) }
        onNodeWithTag(inputTag(settings)).assertIsDisplayed()
        runOnIdle { navigation.back() }
        onNodeWithTag(inputTag(cleanup)).assertTextEquals("Keep this")

        runOnIdle { navigation.back() }
        onNodeWithTag(inputTag(AppDestination.Feed)).assertIsDisplayed()
        onNodeWithTag(inputTag(cleanup)).assertDoesNotExist()
        runOnIdle { navigation.navigateTo(cleanup) }
        onNodeWithTag(inputTag(cleanup)).assertTextEquals("Keep this")
    }

    @Composable
    private fun SectionContent(destination: AppDestination) {
        var text by rememberSaveable { mutableStateOf("") }
        Column(Modifier.fillMaxSize()) {
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.testTag(inputTag(destination)),
            )
            LazyColumn(Modifier.testTag(LIST_TAG).height(LIST_HEIGHT)) {
                items(ROW_COUNT) { row ->
                    Text(row.toString(), Modifier.height(ROW_HEIGHT).testTag(rowTag(row)))
                }
            }
        }
    }

    private class SectionViewModel : ViewModel()

    private companion object {
        const val LIST_TAG = "section-list"
        const val ROW_COUNT = 100
        const val SCROLLED_ROW = 50
        val LIST_HEIGHT = 160.dp
        val ROW_HEIGHT = 32.dp

        fun inputTag(destination: AppDestination) = "input-${destination.id}"

        fun rowTag(index: Int) = "row-$index"
    }
}
