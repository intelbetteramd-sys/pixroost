package app.pixroost.android.library

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import app.pixroost.feature.library.ui.LibraryCopyPreview
import app.pixroost.library.domain.model.LibraryItem

@Composable
internal fun AndroidLibraryCopyPreview(
    runtime: AndroidLibraryRuntime,
    permission: GalleryPermissionState,
    item: LibraryItem,
    modifier: Modifier = Modifier,
) {
    val connection by runtime.connections.state.collectAsState()
    if (permission.canShowPreviews) {
        key(permission.previewEpoch, connection.previewEpoch) {
            LibraryCopyPreview(item, runtime.imageLoader, modifier)
        }
    } else {
        Box(modifier)
    }
}
