package app.pixroost.desktop.video

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import app.pixroost.feature.library.ui.LibraryDetailsController
import app.pixroost.feature.library.ui.LibraryVideoLayout

@Composable
internal fun DesktopVideoRoute(
    video: DesktopVideoController,
    details: LibraryDetailsController,
    detailsOpen: Boolean,
    content: @Composable (Long?) -> Unit,
) {
    val state by video.state.collectAsState()
    val item = state.selectedItem
    DisposableEffect(video) { onDispose { video.close() } }
    val keys = if (item == null || detailsOpen || state.failure != null) {
        Modifier
    } else {
        Modifier.videoKeys(video, state.positionMs)
    }
    LibraryVideoLayout(
        state = state,
        onClose = {
            details.close()
            video.close()
        },
        onWhere = {
            video.pause()
            item?.let(details::open)
        },
        onToggle = video::toggle,
        onSeek = video::seek,
        onRetry = video::retry,
        video = { modifier ->
            val frame by video.frame.collectAsState()
            frame?.let {
                Image(
                    painter = it,
                    contentDescription = state.fileName,
                    modifier = modifier.testTag("desktop-video-frame"),
                    contentScale = ContentScale.Fit,
                )
            }
        },
        modifier = keys,
        detailsOpen = detailsOpen,
    ) { content(item?.assetId) }
}

private fun Modifier.videoKeys(video: DesktopVideoController, positionMs: Long): Modifier = onPreviewKeyEvent { event ->
    val modified = event.isCtrlPressed || event.isAltPressed || event.isMetaPressed || event.isShiftPressed
    if (modified) return@onPreviewKeyEvent false
    when (event.key) {
        Key.Spacebar -> if (event.type == KeyEventType.KeyUp) video.toggle()

        Key.DirectionLeft -> if (event.type == KeyEventType.KeyDown) {
            video.seek(positionMs - DesktopVideoConstants.STEP_MS)
        }

        Key.DirectionRight -> if (event.type == KeyEventType.KeyDown) {
            video.seek(positionMs + DesktopVideoConstants.STEP_MS)
        }

        else -> return@onPreviewKeyEvent false
    }
    true
}
