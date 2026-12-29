package app.pixroost.desktop

import androidx.compose.material3.Text
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import app.pixroost.app.di.startPixroostKoin
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.ui.PixroostRoot
import app.pixroost.core.AppInfo
import app.pixroost.core.logging.AppLogging
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.library.DesktopLibraryRuntime
import app.pixroost.desktop.library.DesktopLibraryWindow
import app.pixroost.desktop.library.desktopLibraryDirectory
import app.pixroost.desktop.video.InstalledVideoCheck
import java.util.ResourceBundle
import javax.swing.JOptionPane
import javax.swing.SwingUtilities
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    if (args.singleOrNull() == "--check-video-installation") exitProcess(InstalledVideoCheck.run())
    AppLogging.install(AppLogging.severityFrom(System.getProperty(DesktopConstants.LOG_LEVEL_PROPERTY)))
    startPixroostKoin(AppPlatform.Desktop)
    val storage = appCatching({ StorageError() }) { DesktopLibraryRuntime.open(desktopLibraryDirectory()) }
    val runtime = storage.getOrNull()
    when {
        runtime != null -> runtime.use {
            // Compose must return to the caller so shutdown completes before the JVM exits.
            application(exitProcessOnExit = false) { DesktopLibraryWindow(runtime, onClose = ::exitApplication) }
        }

        storage is AppResult.Success -> SwingUtilities.invokeAndWait {
            val message = ResourceBundle.getBundle("library").getString("profile_in_use")
            JOptionPane.showMessageDialog(null, message, AppInfo.NAME, JOptionPane.INFORMATION_MESSAGE)
        }

        else -> application {
            Window(onCloseRequest = ::exitApplication, title = AppInfo.NAME) {
                PixroostRoot(feedContent = { Text(ResourceBundle.getBundle("library").getString("storage_error")) })
            }
        }
    }
}
