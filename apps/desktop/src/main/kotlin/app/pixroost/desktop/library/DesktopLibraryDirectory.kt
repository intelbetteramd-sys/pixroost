package app.pixroost.desktop.library

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions

/** Pixroost keeps its database and previews under the current OS user's application data. */
internal fun desktopLibraryDirectory(profile: String): Path {
    val home = Path.of(System.getProperty("user.home"))
    val os = System.getProperty("os.name")
    val directory = when {
        os.startsWith("Windows", ignoreCase = true) -> {
            val localAppData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }?.let { Path.of(it) }
            (localAppData?.takeIf { it.isAbsolute } ?: home.resolve("AppData/Local")).resolve(profile)
        }

        os.startsWith("Mac", ignoreCase = true) -> home.resolve("Library/Application Support/Pixroost")

        else -> {
            val xdgData = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let { Path.of(it) }
            (xdgData?.takeIf { it.isAbsolute } ?: home.resolve(".local/share")).resolve(profile.lowercase())
        }
    }
    if ("posix" in directory.fileSystem.supportedFileAttributeViews()) {
        val ownerOnly = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"))
        Files.createDirectories(directory, ownerOnly)
    } else {
        Files.createDirectories(directory)
    }
    return directory.toRealPath()
}
