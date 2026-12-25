package app.pixroost.android.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.feature.library.ui.LibraryDetailsRoute
import app.pixroost.feature.library.ui.LibraryFeedRoute
import app.pixroost.feature.library.ui.LibraryThumbnail
import app.pixroost.feature.library.ui.LibraryUnavailableScreen
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.sources.api.domain.model.MediaType

@Composable
internal fun AndroidLibraryFeed(
    library: AndroidLibraryViewModel,
    onConnect: () -> Unit,
    onOpenSettings: () -> Unit,
    onOriginalPermission: () -> Unit,
) {
    val runtime = library.runtime
    if (runtime == null) {
        LibraryUnavailableScreen()
        return
    }
    val connection by runtime.connections.state.collectAsState()
    val permission by library.permission.collectAsState()
    val needsAccess = !permission.hasReadAccess && (permission.deniedByUser || connection.connectedSources > 0)

    LibraryDetailsRoute(
        controller = runtime.details,
        accessError = if (needsAccess) PermissionDeniedError() else null,
        preview = { item, modifier ->
            AndroidLibraryCopyPreview(runtime, permission, item, modifier)
        },
    ) { onDetails, detailsId ->
        AndroidLibraryPhoto(runtime, permission, onOpenSettings, onOriginalPermission) { onOpen, selectedId ->
            LibraryFeedRoute(
                controller = runtime.controller,
                modifier = Modifier.fillMaxSize(),
                isSynchronizing = connection.isSynchronizing,
                isLimitedAccess = permission.isLimited,
                connectionError = if (needsAccess) PermissionDeniedError() else permission.error ?: connection.error,
                connectAction = if (needsAccess) LibraryConnectAction.Settings else LibraryConnectAction.Gallery,
                onConnect = if (needsAccess) onOpenSettings else onConnect,
                onRefresh = library::requestRefresh,
                onOpen = { if (it.type == MediaType.PHOTO) onOpen(it) else onDetails(it) },
                selectedAssetId = selectedId ?: detailsId,
                photoOpen = selectedId != null,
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
}
