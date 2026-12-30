package app.pixroost.desktop.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import app.pixroost.app.ui.PaneFocus
import app.pixroost.app.ui.PixroostRoot
import app.pixroost.core.AppInfo
import app.pixroost.desktop.instance.DesktopInstance
import app.pixroost.desktop.shell.DesktopShell
import app.pixroost.desktop.shell.DesktopTray
import app.pixroost.desktop.shell.DesktopWindowFocus
import app.pixroost.desktop.shell.LinuxWindowRequests
import app.pixroost.desktop.video.DesktopVideoController
import app.pixroost.feature.library.ui.closeIfOpen

@Composable
internal fun DesktopLibraryWindow(
    runtime: DesktopLibraryRuntime,
    instance: DesktopInstance,
    video: DesktopVideoController = runtime.video,
    startInTray: Boolean = false,
    onExit: () -> Unit,
) {
    val state = rememberWindowState()
    val shell = remember(runtime, video) { DesktopShell(video::pause, onExit, startInTray) }
    DisposableEffect(shell, instance) {
        val listener = instance.listenForQuit(shell::quit, shell::show)
        val linux = if (LinuxWindowRequests.supported) {
            LinuxWindowRequests.listen(
                runtime.directory,
                shell::show,
            )
        } else {
            null
        }
        val tray = if (!LinuxWindowRequests.supported || linux != null) DesktopTray.install(shell) else null
        if (tray == null) shell.onTrayChanged(false)
        onDispose {
            listener.close()
            tray?.close()
            linux?.close()
        }
    }
    Window(onCloseRequest = shell::closeWindow, title = AppInfo.NAME, visible = shell.visible, state = state) {
        val photo by runtime.photo.state.collectAsState()
        val videoState by video.state.collectAsState()
        val paneFocus = remember { PaneFocus() }
        DisposableEffect(window, shell) {
            val focus = DesktopWindowFocus(window, shell, paneFocus, runtime::onWindowFocus, video::pause) {
                state.isMinimized = false
            }
            onDispose { focus.close() }
        }
        PixroostRoot(
            paneFocus = paneFocus,
            feedImmersive = photo.selectedItem != null || videoState.selectedItem != null,
            feedContent = { DesktopLibraryFeed(runtime, video) { runtime.chooser.show(window) } },
            feedEscape = { runtime.details.closeIfOpen() || video.close() || runtime.photo.closeIfOpen() },
        )
    }
}
