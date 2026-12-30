package app.pixroost.desktop.startup

import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.video.DesktopVideo
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

internal object StartupInstallation {
    private object WindowsEntry : StartupEntry {
        override var command: String?
            get() = WindowsLogin.read()
            set(value) = WindowsLogin.write(value)
    }

    fun current(profile: Path): DesktopStartup {
        val unavailable = DesktopStartup(profile, null, WindowsEntry)
        if (File.separatorChar != '\\') return unavailable
        return appCatching {
            when {
                WindowsLogin.packaged() -> DesktopStartup(profile, null, WindowsEntry, packaged = true)
                DesktopVideo.trial() -> unavailable
                else -> DesktopStartup(profile, installedLauncher(), WindowsEntry)
            }
        }.getOrNull() ?: unavailable
    }

    private fun installedLauncher(): Path? {
        val programFiles = Path.of(checkNotNull(System.getenv("ProgramFiles"))).toRealPath()
        val launcher = Path.of(ProcessHandle.current().info().command().orElseThrow()).toRealPath()
        val location = StartupInstallation::class.java.protectionDomain.codeSource.location
        val jar = Path.of(location.toURI()).toRealPath()
        return launcher.takeIf { Files.isRegularFile(jar) && matches(programFiles, it, jar) }
    }

    internal fun matches(programFiles: Path, launcher: Path, jar: Path): Boolean {
        val install = programFiles.resolve("Pixroost")
        return programFiles.isAbsolute && launcher == install.resolve("Pixroost.exe") &&
            jar.parent == install.resolve("app") && jar.fileName.toString().endsWith(".jar")
    }
}
