package app.pixroost.android.library

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.feature.library.ui.LibraryPhotoRoute
import app.pixroost.feature.library.ui.closeIfOpen
import app.pixroost.feature.library.ui.model.LibraryPhotoAccess
import app.pixroost.library.domain.model.LibraryItem

@Composable
internal fun AndroidLibraryPhoto(
    runtime: AndroidLibraryRuntime,
    permission: GalleryPermissionState,
    onMediaPermission: () -> Unit,
    onOriginalPermission: () -> Unit,
    content: @Composable ((LibraryItem) -> Unit, Long?) -> Unit,
) {
    val connection by runtime.connections.state.collectAsState()
    val details by runtime.details.state.collectAsState()
    val photo by runtime.photo.state.collectAsState()
    val locationRequired = !GalleryOriginalPermission.granted(LocalContext.current)
    val blocked = !permission.canShowPreviews || locationRequired
    BackHandler(enabled = details.selectedItem != null || photo.selectedItem != null) {
        if (!runtime.details.closeIfOpen()) runtime.photo.close()
    }
    LibraryPhotoRoute(
        runtime.photo,
        LibraryPhotoAccess(connection.previewEpoch, permission.previewEpoch),
        runtime.details::open,
        feed = runtime.controller,
        accessError = if (blocked) PermissionDeniedError() else null,
        needsOriginalPermission = permission.canShowPreviews && locationRequired,
        onPermission = when {
            !permission.canShowPreviews -> onMediaPermission
            locationRequired -> onOriginalPermission
            else -> null
        },
        detailsOpen = details.selectedItem != null,
        onCloseDetails = runtime.details::close,
        content = content,
    )
}
