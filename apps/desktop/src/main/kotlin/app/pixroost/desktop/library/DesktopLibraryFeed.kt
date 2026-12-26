package app.pixroost.desktop.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import app.pixroost.core.result.StorageError
import app.pixroost.feature.library.ui.LibraryCopyPreview
import app.pixroost.feature.library.ui.LibraryDetailsRoute
import app.pixroost.feature.library.ui.LibraryFeedRoute
import app.pixroost.feature.library.ui.LibraryPhotoRoute
import app.pixroost.feature.library.ui.LibraryThumbnail
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.feature.library.ui.model.LibraryPhotoAccess
import app.pixroost.sources.api.domain.model.MediaType
import java.util.ResourceBundle

@Composable
internal fun DesktopLibraryFeed(runtime: DesktopLibraryRuntime, onConnect: () -> Unit) {
    val state by runtime.connections.state.collectAsState()
    val failedWatchers by runtime.failedWatcherIds.collectAsState()
    val unresolved by runtime.needsReconnection.collectAsState()
    LibraryDetailsRoute(
        controller = runtime.details,
        preview = { item, modifier ->
            key(state.previewEpoch) { LibraryCopyPreview(item, runtime.imageLoader, modifier) }
        },
    ) { onDetails, detailsId ->
        LibraryPhotoRoute(
            runtime.photo,
            LibraryPhotoAccess(state.previewEpoch),
            runtime.details::open,
            feed = runtime.controller,
            detailsOpen = detailsId != null,
            onCloseDetails = runtime.details::close,
        ) { onOpen, selectedId ->
            LibraryFeedRoute(
                controller = runtime.controller,
                isSynchronizing = state.isSynchronizing,
                connectionError = state.error ?: if (unresolved) StorageError() else null,
                sourceWarning = if (failedWatchers.isEmpty()) {
                    null
                } else {
                    ResourceBundle.getBundle("library").getString("folder_watch_warning")
                },
                connectAction = LibraryConnectAction.Folder,
                onConnect = onConnect,
                onRefresh = runtime::requestRefresh,
                onOpen = { if (it.type == MediaType.PHOTO) onOpen(it) else onDetails(it) },
                selectedAssetId = selectedId ?: detailsId,
                photoOpen = selectedId != null,
                thumbnail = { item, modifier ->
                    key(state.previewEpoch) { LibraryThumbnail(item, runtime.imageLoader, modifier) }
                },
            )
        }
    }
}
