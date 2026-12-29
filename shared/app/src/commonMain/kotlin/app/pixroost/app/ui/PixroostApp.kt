package app.pixroost.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.navigation.NavigationStyle
import app.pixroost.app.ui.component.AppNavigationHost
import app.pixroost.app.ui.component.BottomBarLayout
import app.pixroost.app.ui.component.PaneLayout
import app.pixroost.app.ui.component.RailLayout
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.designsystem.theme.PixroostTokens

/** The app on every platform: picks the navigation style for the window and shows the current section. */
@Composable
fun PixroostApp(
    sections: AppSections,
    platform: AppPlatform,
    modifier: Modifier = Modifier,
    darkTheme: Boolean = isSystemInDarkTheme(),
    appBarActions: @Composable (AppDestination) -> Unit = {},
    onEscape: (AppDestination) -> Boolean = { false },
    immersiveFeed: Boolean = false,
    paneFocus: PaneFocus? = null,
    sectionContent: @Composable (AppDestination) -> Unit = { PlaceholderScreen(it) },
) {
    val state = rememberNavigationState(sections)
    val backStack by state.backStack.collectAsState()
    val current = backStack.last()
    val onSelect: (AppDestination) -> Unit = { state.navigateTo(it) }
    // Keep the host and its section state when the window switches navigation layouts.
    val navigationHost = remember(sections, state) {
        movableContentOf { stack: List<AppDestination>, content: @Composable (AppDestination) -> Unit ->
            AppNavigationHost(sections, stack, onBack = { state.back() }, sectionContent = content)
        }
    }
    val actionsHost = remember {
        movableContentOf { destination: AppDestination, actions: @Composable (AppDestination) -> Unit ->
            actions(destination)
        }
    }

    val formFactor = if (platform == AppPlatform.Desktop) PixroostFormFactor.Desktop else PixroostFormFactor.Mobile
    PixroostTheme(darkTheme = darkTheme, formFactor = formFactor) {
        // Measure safe height here without adding a subcomposition around the movable photo host.
        // Consume side insets inside each layout so navigation and feed use the same window width.
        val safeArea = if (platform == AppPlatform.Mobile) {
            Modifier.background(PixroostTokens.colors.background)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
        } else {
            Modifier
        }
        BoxWithConstraints(
            modifier.then(safeArea).onPreviewKeyEvent {
                it.key == Key.Escape && it.type == KeyEventType.KeyUp && onEscape(current)
            },
        ) {
            val content: @Composable () -> Unit = { navigationHost(backStack, sectionContent) }
            val actions: @Composable () -> Unit = { actionsHost(current, appBarActions) }
            if (current == AppDestination.Feed && immersiveFeed) {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) { content() }
                return@BoxWithConstraints
            }
            when (NavigationStyle.forWindow(platform, maxWidth.value.toInt())) {
                NavigationStyle.BottomBar -> BottomBarLayout(
                    sections = sections,
                    current = current,
                    selected = state.selectedPrimary,
                    availableHeight = maxHeight,
                    onSelect = onSelect,
                    appBarActions = actions,
                    content = content,
                )

                NavigationStyle.Rail -> RailLayout(
                    sections,
                    current,
                    onSelect,
                    appBarActions = actions,
                    content = content,
                )

                NavigationStyle.Pane ->
                    PaneLayout(sections, current, onSelect, paneFocus = paneFocus, content = content)
            }
        }
    }
}
