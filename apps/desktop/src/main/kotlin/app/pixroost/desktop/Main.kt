package app.pixroost.desktop

import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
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
import app.pixroost.desktop.instance.DesktopInstance
import app.pixroost.desktop.library.DesktopLibraryRuntime
import app.pixroost.desktop.library.DesktopLibraryWindow
import app.pixroost.desktop.library.desktopLibraryDirectory
import app.pixroost.desktop.library.showProfileInUse
import app.pixroost.desktop.video.InstalledVideoCheck
import java.util.ResourceBundle
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    if (args.singleOrNull() == "--check-video-installation") exitProcess(InstalledVideoCheck.run())
    DesktopInstance.quitExitCode(args)?.let { exitProcess(it) }
    AppLogging.install(AppLogging.severityFrom(System.getProperty(DesktopConstants.LOG_LEVEL_PROPERTY)))
    val ownership = appCatching({ StorageError() }) { DesktopInstance.tryAcquire() }
    if (ownership is AppResult.Success && ownership.value == null) return

    ownership.getOrNull().use { instance ->
        startPixroostKoin(AppPlatform.Desktop)
        val storage = instance?.let {
            appCatching({ StorageError() }) { DesktopLibraryRuntime.open(desktopLibraryDirectory(it.profile)) }
        }
        if (storage is AppResult.Success && storage.value == null) {
            showProfileInUse(requireNotNull(instance))
            return
        }

        // Compose returns first, then the runtime drains Room and releases the profile before the mutex.
        storage?.getOrNull().use { runtime ->
            application(exitProcessOnExit = false) {
                DisposableEffect(instance) {
                    val listener = instance?.listenForQuit(::exitApplication)
                    onDispose { listener?.close() }
                }
                if (runtime != null) {
                    DesktopLibraryWindow(runtime, onClose = ::exitApplication)
                } else {
                    Window(onCloseRequest = ::exitApplication, title = AppInfo.NAME) {
                        PixroostRoot(feedContent = {
                            Text(ResourceBundle.getBundle("library").getString("storage_error"))
                        })
                    }
                }
            }
        }
    }
}
