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
import app.pixroost.desktop.library.DesktopLibraryRuntime
import app.pixroost.desktop.library.DesktopLibraryWindow
import app.pixroost.desktop.library.desktopLibraryDirectory
import kotlinx.coroutines.runBlocking
import java.util.ResourceBundle

fun main() {
    AppLogging.install(AppLogging.severityFrom(System.getProperty(DesktopConstants.LOG_LEVEL_PROPERTY)))
    startPixroostKoin(AppPlatform.Desktop)
    val storage = appCatching({ StorageError() }) { DesktopLibraryRuntime(desktopLibraryDirectory()) }
    when (storage) {
        is AppResult.Success -> {
            val runtime = storage.value
            try {
                runtime.start()
                application { DesktopLibraryWindow(runtime, ::exitApplication) }
            } finally {
                // application returns after the window and its thumbnail requests have been disposed.
                runBlocking { runtime.close() }
            }
        }

        is AppResult.Failure -> application {
            Window(onCloseRequest = ::exitApplication, title = AppInfo.NAME) {
                PixroostRoot(feedContent = { Text(ResourceBundle.getBundle("library").getString("storage_error")) })
            }
        }
    }
}
