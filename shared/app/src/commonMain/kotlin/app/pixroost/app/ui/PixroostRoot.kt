package app.pixroost.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.navigation.AppSections
import org.koin.compose.koinInject

/**
 * The app as the entry points start it: dependencies come from the Koin container
 * ([app.pixroost.app.di.startPixroostKoin]). Everything below takes them as parameters.
 */
@Composable
fun PixroostRoot(
    modifier: Modifier = Modifier,
    sectionContent: @Composable (AppDestination) -> Unit = { PlaceholderScreen(it) },
    feedContent: (@Composable () -> Unit)? = null,
    feedActions: (@Composable () -> Unit)? = null,
    feedEscape: (() -> Boolean)? = null,
    feedImmersive: Boolean = false,
    paneFocus: PaneFocus? = null,
) {
    PixroostApp(
        sections = koinInject<AppSections>(),
        platform = koinInject<AppPlatform>(),
        modifier = modifier,
        onEscape = { destination -> destination == AppDestination.Feed && feedEscape?.invoke() == true },
        immersiveFeed = feedImmersive,
        paneFocus = paneFocus,
        appBarActions = { destination ->
            if (destination == AppDestination.Feed) feedActions?.invoke()
        },
        sectionContent = { destination ->
            if (destination == AppDestination.Feed && feedContent != null) {
                feedContent()
            } else {
                sectionContent(destination)
            }
        },
    )
}
