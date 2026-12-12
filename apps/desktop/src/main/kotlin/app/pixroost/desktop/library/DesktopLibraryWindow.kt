package app.pixroost.desktop.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.window.Window
import app.pixroost.app.ui.PixroostRoot
import app.pixroost.core.AppInfo
import app.pixroost.feature.library.ui.closeIfOpen
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent

@Composable
internal fun DesktopLibraryWindow(runtime: DesktopLibraryRuntime, onClose: () -> Unit) {
    Window(onCloseRequest = onClose, title = AppInfo.NAME) {
        DisposableEffect(window, runtime) {
            val listener = object : WindowAdapter() {
                override fun windowGainedFocus(event: WindowEvent) = runtime.onWindowFocus()
            }
            window.addWindowFocusListener(listener)
            onDispose { window.removeWindowFocusListener(listener) }
        }
        PixroostRoot(
            feedContent = { DesktopLibraryFeed(runtime) { runtime.chooser.show(window) } },
            feedEscape = runtime.details::closeIfOpen,
        )
    }
}
