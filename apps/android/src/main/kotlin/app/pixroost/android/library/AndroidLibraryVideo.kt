package app.pixroost.android.library

import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.viewinterop.AndroidView
import app.pixroost.android.library.video.VideoSession
import app.pixroost.feature.library.ui.LibraryDetailsController
import app.pixroost.feature.library.ui.LibraryVideoLayout
import app.pixroost.feature.library.ui.model.LibraryVideoFailure

@Composable
internal fun AndroidLibraryVideo(
    session: VideoSession,
    details: LibraryDetailsController,
    detailsOpen: Boolean,
    onSettings: () -> Unit,
    onOriginalPermission: () -> Unit,
    content: @Composable (Long?) -> Unit,
) {
    val state by session.state.collectAsState()
    val engine by session.engine.collectAsState()
    DisposableEffect(session) { onDispose { session.close() } }
    BackHandler(enabled = state.selectedItem != null && !detailsOpen) { session.close() }
    LibraryVideoLayout(
        state = state,
        onClose = {
            details.close()
            session.close()
        },
        onWhere = {
            session.pause()
            state.selectedItem?.let(details::open)
        },
        onToggle = session::toggle,
        onSeek = session::seek,
        onRetry = when (state.failure) {
            LibraryVideoFailure.METADATA -> onOriginalPermission
            LibraryVideoFailure.ACCESS -> onSettings
            else -> session::retry
        },
        video = { modifier ->
            engine?.let { player ->
                key(player) {
                    AndroidView(
                        factory = { context -> TextureView(context).also(player::attach) },
                        modifier = modifier,
                        onReset = null,
                        onRelease = player::detach,
                    )
                }
            }
        },
        detailsOpen = detailsOpen,
    ) { content(state.selectedItem?.assetId) }
}
