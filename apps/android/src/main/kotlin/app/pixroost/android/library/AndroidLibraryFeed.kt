package app.pixroost.android.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.pixroost.android.R
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.feature.library.ui.LibraryFeedRoute
import app.pixroost.feature.library.ui.LibraryThumbnail
import app.pixroost.feature.library.ui.model.LibraryConnectAction

@Composable
internal fun AndroidLibraryFeed(library: AndroidLibraryViewModel, onConnect: () -> Unit, onOpenSettings: () -> Unit) {
    val runtime = library.runtime
    if (runtime == null) {
        Text(stringResource(R.string.library_storage_error))
        return
    }
    val connection by runtime.connections.state.collectAsState()
    val permission by library.permission.collectAsState()
    val needsAccess = !permission.hasReadAccess && (permission.deniedByUser || connection.connectedSources > 0)

    Column {
        if (needsAccess) {
            TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.library_open_settings)) }
        }
        if (permission.isLimited) {
            TextButton(onClick = onConnect) { Text(stringResource(R.string.library_change_selection)) }
        }
        LibraryFeedRoute(
            controller = runtime.controller,
            modifier = Modifier.weight(1f),
            isSynchronizing = connection.isSynchronizing,
            connectionError = if (needsAccess) PermissionDeniedError() else connection.error,
            connectAction = LibraryConnectAction.Gallery,
            onConnect = onConnect,
            onRefresh = runtime::requestRefresh,
            thumbnail = { item, modifier ->
                if (permission.canShowPreviews) {
                    key(permission.previewEpoch, connection.previewEpoch) {
                        LibraryThumbnail(item, runtime.imageLoader, modifier)
                    }
                } else {
                    Box(modifier)
                }
            },
        )
    }
}
