package app.pixroost.desktop.firstrun.ui

import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.firstrun.SetupSelection
import java.awt.Window
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

/** Compose Desktop dispatches the picker effect on the Swing event thread. */
internal fun chooseSetupDirectory(window: Window): SetupSelection? {
    check(SwingUtilities.isEventDispatchThread())
    var selection: SetupSelection? = null
    val chooser = JFileChooser().apply {
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        isMultiSelectionEnabled = false
        addActionListener {
            if (it.actionCommand == JFileChooser.APPROVE_SELECTION) {
                selection = appCatching { SetupSelection.capture(selectedFile.toPath()) }.getOrNull()
            }
        }
    }
    return when (chooser.showOpenDialog(window)) {
        JFileChooser.APPROVE_OPTION -> checkNotNull(selection)
        JFileChooser.CANCEL_OPTION -> null
        else -> error("Folder picker unavailable")
    }
}
