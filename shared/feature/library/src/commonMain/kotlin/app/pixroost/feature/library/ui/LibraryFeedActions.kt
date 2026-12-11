package app.pixroost.feature.library.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import app.pixroost.feature.library.ui.component.LibraryActionsMenu
import app.pixroost.feature.library.ui.component.LibraryGridConstants
import app.pixroost.feature.library.ui.component.LibraryWindow
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.feature.library.ui.model.LibraryGridDensity

/** Real commands for the mobile app bar or desktop feed header. */
@Composable
fun LibraryFeedActions(
    isSynchronizing: Boolean,
    connectAction: LibraryConnectAction?,
    onConnect: (() -> Unit)?,
    onRefresh: (() -> Unit)?,
    modifier: Modifier = Modifier,
    selectedColumns: Int? = null,
    onSelectDensity: ((Int) -> Unit)? = null,
) {
    val default = if (LocalDensity.current.fontScale >= LibraryGridConstants.LARGE_FONT_SCALE) {
        LibraryGridDensity.Large
    } else {
        LibraryGridDensity.Standard
    }
    val density = LibraryGridDensity.entries.firstOrNull { it.columns == selectedColumns } ?: default
    val densityAction = onSelectDensity.takeIf { LibraryWindow.isPhone() }
    LibraryActionsMenu(density, densityAction, isSynchronizing, connectAction, onConnect, onRefresh, modifier)
}
