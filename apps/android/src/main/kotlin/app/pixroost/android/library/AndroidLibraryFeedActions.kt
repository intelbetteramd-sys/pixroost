package app.pixroost.android.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.pixroost.feature.library.ui.LibraryFeedActions
import app.pixroost.feature.library.ui.model.LibraryConnectAction

/** Uses the same runtime and controller as the feed; opening the menu never starts a scan. */
@Composable
internal fun AndroidLibraryFeedActions(
    library: AndroidLibraryViewModel,
    onConnect: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val runtime = library.runtime ?: return
    val connection by runtime.connections.state.collectAsState()
    val feed by runtime.controller.state.collectAsState()
    val permission by library.permission.collectAsState()
    val needsAccess = !permission.hasReadAccess && (permission.deniedByUser || connection.connectedSources > 0)
    LibraryFeedActions(
        isSynchronizing = connection.isSynchronizing,
        connectAction = if (needsAccess) LibraryConnectAction.Settings else LibraryConnectAction.Gallery,
        onConnect = if (needsAccess) onOpenSettings else onConnect,
        onRefresh = runtime::requestRefresh,
        selectedColumns = feed.selectedColumns,
        onSelectDensity = runtime.controller::selectDensity,
    )
}
