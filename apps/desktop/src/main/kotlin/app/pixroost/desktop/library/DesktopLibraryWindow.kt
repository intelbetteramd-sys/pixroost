package app.pixroost.desktop.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import app.pixroost.app.ui.PaneFocus
import app.pixroost.core.AppInfo
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.desktop.firstrun.SetupStep
import app.pixroost.desktop.firstrun.ui.SetupScreen
import app.pixroost.desktop.firstrun.ui.chooseSetupDirectory
import app.pixroost.desktop.instance.DesktopInstance
import app.pixroost.desktop.shell.DesktopShell
import app.pixroost.desktop.shell.DesktopTray
import app.pixroost.desktop.shell.DesktopWindowFocus
import app.pixroost.desktop.shell.LinuxWindowRequests
import app.pixroost.desktop.video.DesktopVideoController
import java.util.ResourceBundle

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
    val setup by runtime.setup.state.collectAsState()
    val title = if (setup.step == SetupStep.Feed) AppInfo.NAME else ResourceBundle.getBundle("setup").getString("title")
    Window(onCloseRequest = shell::closeWindow, title = title, visible = shell.visible, state = state) {
        val paneFocus = remember { PaneFocus() }
        DisposableEffect(window, shell) {
            val focus = DesktopWindowFocus(window, shell, paneFocus, runtime::onWindowFocus, video::pause) {
                state.isMinimized = false
            }
            onDispose { focus.close() }
        }
        if (setup.step == SetupStep.Feed) {
            DesktopLibraryContent(runtime, video, window, paneFocus)
        } else {
            PixroostTheme(formFactor = PixroostFormFactor.Desktop) {
                SetupScreen(setup, runtime.setup, shell.trayAvailable, picker = { chooseSetupDirectory(window) })
            }
        }
    }
}
