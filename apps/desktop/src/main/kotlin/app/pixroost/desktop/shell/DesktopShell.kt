package app.pixroost.desktop.shell

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A hidden window keeps its composition, navigation stack and library runtime. All commands run on the EDT. */
internal class DesktopShell(
    private val pauseVideo: () -> Unit,
    private val exit: () -> Unit,
    startInTray: Boolean = false,
) {
    var visible by mutableStateOf(!startInTray)
        private set
    var trayAvailable by mutableStateOf(false)
        private set
    var trayReady: () -> Boolean = { true }
    private var exiting = false
    var beforeHide: () -> Unit = {}
    var bringToFront: () -> Unit = {}

    fun onTrayChanged(available: Boolean) {
        trayAvailable = available
        if (!visible && (!available || !trayReady())) show()
    }

    fun closeWindow() {
        if (exiting) return
        if (!trayAvailable || !trayReady()) return quit()
        beforeHide()
        pauseVideo()
        visible = false
    }

    fun show() {
        if (exiting) return
        visible = true
        bringToFront()
    }

    fun quit() {
        if (exiting) return
        exiting = true
        pauseVideo()
        exit()
    }
}
