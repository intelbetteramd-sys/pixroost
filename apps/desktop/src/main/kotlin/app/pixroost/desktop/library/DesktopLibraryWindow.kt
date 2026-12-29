package app.pixroost.desktop.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.Window
import app.pixroost.app.ui.PixroostRoot
import app.pixroost.core.AppInfo
import app.pixroost.desktop.video.DesktopVideoController
import app.pixroost.feature.library.ui.closeIfOpen
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent

@Composable
internal fun DesktopLibraryWindow(
    runtime: DesktopLibraryRuntime,
    video: DesktopVideoController = runtime.video,
    onClose: () -> Unit,
) {
    Window(onCloseRequest = onClose, title = AppInfo.NAME) {
        val photo by runtime.photo.state.collectAsState()
        val videoState by video.state.collectAsState()
        DisposableEffect(window, runtime, video) {
            val listener = object : WindowAdapter() {
                override fun windowGainedFocus(event: WindowEvent) = runtime.onWindowFocus()
                override fun windowLostFocus(event: WindowEvent) = video.pause()
            }
            window.addWindowFocusListener(listener)
            onDispose { window.removeWindowFocusListener(listener) }
        }
        PixroostRoot(
            feedImmersive = photo.selectedItem != null || videoState.selectedItem != null,
            feedContent = { DesktopLibraryFeed(runtime, video) { runtime.chooser.show(window) } },
            feedEscape = { runtime.details.closeIfOpen() || video.close() || runtime.photo.closeIfOpen() },
        )
    }
}
