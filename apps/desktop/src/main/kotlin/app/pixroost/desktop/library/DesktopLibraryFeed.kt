package app.pixroost.desktop.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import app.pixroost.feature.library.ui.LibraryCopyPreview
import app.pixroost.feature.library.ui.LibraryDetailsRoute
import app.pixroost.feature.library.ui.LibraryFeedRoute
import app.pixroost.feature.library.ui.LibraryThumbnail
import app.pixroost.feature.library.ui.model.LibraryConnectAction

@Composable
internal fun DesktopLibraryFeed(runtime: DesktopLibraryRuntime, onConnect: () -> Unit) {
    val state by runtime.connections.state.collectAsState()
    LibraryDetailsRoute(
        controller = runtime.details,
        preview = { item, modifier ->
            key(state.previewEpoch) { LibraryCopyPreview(item, runtime.imageLoader, modifier) }
        },
    ) { onOpen, selectedId ->
        LibraryFeedRoute(
            controller = runtime.controller,
            isSynchronizing = state.isSynchronizing,
            connectionError = state.error,
            connectAction = LibraryConnectAction.Folder,
            onConnect = onConnect,
            onRefresh = runtime::requestRefresh,
            onOpen = onOpen,
            selectedAssetId = selectedId,
            thumbnail = { item, modifier ->
                key(state.previewEpoch) { LibraryThumbnail(item, runtime.imageLoader, modifier) }
            },
        )
    }
}
