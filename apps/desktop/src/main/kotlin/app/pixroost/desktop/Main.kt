package app.pixroost.desktop

import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.pixroost.app.di.startPixroostKoin
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.ui.PixroostRoot
import app.pixroost.core.AppInfo
import app.pixroost.core.logging.AppLogging
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.firstrun.SetupStep
import app.pixroost.desktop.instance.DesktopInstance
import app.pixroost.desktop.library.DesktopLibraryRuntime
import app.pixroost.desktop.library.DesktopLibraryWindow
import app.pixroost.desktop.library.desktopLibraryDirectory
import app.pixroost.desktop.library.showProfileInUse
import app.pixroost.desktop.startup.StartupConstants
import app.pixroost.desktop.video.InstalledVideoCheck
import java.util.ResourceBundle
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    if (args.singleOrNull() == "--check-video-installation") exitProcess(InstalledVideoCheck.run())
    DesktopInstance.quitExitCode(args)?.let { exitProcess(it) }
    AppLogging.install(AppLogging.severityFrom(System.getProperty(DesktopConstants.LOG_LEVEL_PROPERTY)))
    val autoLaunch = args.singleOrNull() == StartupConstants.ARGUMENT
    val ownership = appCatching({ StorageError() }) { DesktopInstance.tryAcquire(activateExisting = !autoLaunch) }
    if (ownership is AppResult.Success && ownership.value == null) return

    ownership.getOrNull().use { instance ->
        startPixroostKoin(AppPlatform.Desktop)
        val storage = instance?.let {
            appCatching({ StorageError() }) {
                val directory = desktopLibraryDirectory(it.profile)
                val runtime = DesktopLibraryRuntime.open(directory)
                if (runtime == null) showProfileInUse(it, directory)
                runtime
            }
        }
        if (storage is AppResult.Success && storage.value == null) return

        // Compose returns first, then the runtime drains Room and releases the profile before the mutex.
        storage?.getOrNull().use { runtime ->
            val login = autoLaunch && runtime?.initialStep == SetupStep.Feed && runtime.startup.startInTray(args)
            application(exitProcessOnExit = false) {
                if (runtime != null) {
                    DesktopLibraryWindow(
                        runtime,
                        requireNotNull(instance),
                        startInTray = login,
                        onExit = ::exitApplication,
                    )
                } else {
                    val state = rememberWindowState()
                    val quit = ::exitApplication
                    Window(onCloseRequest = quit, title = AppInfo.NAME, state = state) {
                        DisposableEffect(instance, window) {
                            val listener = instance?.listenForQuit(quit) {
                                state.isMinimized = false
                                window.toFront()
                            }
                            onDispose { listener?.close() }
                        }
                        PixroostRoot(feedContent = {
                            Text(ResourceBundle.getBundle("library").getString("storage_error"))
                        })
                    }
                }
            }
        }
    }
    // A failed XEmbed registration can leave an AWT peer alive. Exit only after both owners have closed.
    exitProcess(0)
}
