package app.pixroost.desktop.firstrun.ui

import java.awt.Window
import java.nio.file.Path
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

/** Compose Desktop dispatches the picker effect on the Swing event thread. */
internal fun chooseSetupDirectory(window: Window): Path? {
    check(SwingUtilities.isEventDispatchThread())
    val chooser = JFileChooser().apply {
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        isMultiSelectionEnabled = false
    }
    return when (chooser.showOpenDialog(window)) {
        JFileChooser.APPROVE_OPTION -> chooser.selectedFile.toPath()
        JFileChooser.CANCEL_OPTION -> null
        else -> error("Folder picker unavailable")
    }
}
