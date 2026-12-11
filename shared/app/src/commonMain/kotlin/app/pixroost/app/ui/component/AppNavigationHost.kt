package app.pixroost.app.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreProvider
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.ui.PlaceholderScreen

/** Keeps one decorated stack per section and displays the entries selected by [backStack]. */
@Composable
internal fun AppNavigationHost(
    sections: AppSections,
    backStack: List<AppDestination>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    sectionContent: @Composable (AppDestination) -> Unit = { PlaceholderScreen(it) },
) {
    val currentContent by rememberUpdatedState(sectionContent)
    val storeProvider = rememberViewModelStoreProvider(parent = LocalViewModelStoreOwner.current)
    // Keep every section in its own stack so switching sections never pops its entry.
    val entriesBySection = sections.all.distinct().associateWith { section ->
        key(section.id) {
            rememberDecoratedNavEntries(
                backStack = listOf(section),
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(storeProvider),
                ),
                entryProvider = { destination ->
                    NavEntry(destination, contentKey = destination.id) { currentContent(it) }
                },
            ).single()
        }
    }

    NavDisplay(
        entries = backStack.map(entriesBySection::getValue),
        modifier = modifier,
        onBack = onBack,
    )
}
