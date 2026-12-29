package app.pixroost.desktop.library

import app.pixroost.core.AppInfo
import app.pixroost.desktop.instance.DesktopInstance
import app.pixroost.desktop.shell.LinuxWindowRequests
import java.nio.file.Path
import java.util.ResourceBundle
import javax.swing.JOptionPane
import javax.swing.SwingUtilities

/** A different session may hold the profile. Keep the installer channel active during the dialog. */
internal fun showProfileInUse(instance: DesktopInstance, directory: Path) {
    if (LinuxWindowRequests.supported && LinuxWindowRequests.request(directory)) return
    SwingUtilities.invokeAndWait {
        val message = ResourceBundle.getBundle("library").getString("profile_in_use")
        val pane = JOptionPane(message, JOptionPane.INFORMATION_MESSAGE)
        val dialog = pane.createDialog(null, AppInfo.NAME)
        try {
            instance.listenForQuit(dialog::dispose, dialog::toFront).use { dialog.isVisible = true }
        } finally {
            dialog.dispose()
        }
    }
}
