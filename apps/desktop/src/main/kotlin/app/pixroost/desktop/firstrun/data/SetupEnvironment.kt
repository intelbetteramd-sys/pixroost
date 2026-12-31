package app.pixroost.desktop.firstrun.data

import app.pixroost.desktop.archive.ArchiveCloud
import app.pixroost.desktop.archive.ArchiveClouds
import app.pixroost.desktop.archive.ArchiveLocations
import app.pixroost.desktop.archive.WindowsArchiveVolumes
import java.io.File
import java.nio.file.Path

/** Device discovery is replaceable so setup tests never need an account or a real photo directory. */
internal class SetupEnvironment(
    val pictures: () -> Path? = ::picturesDirectory,
    val cloud: (Path) -> ArchiveCloud? = ArchiveClouds::detect,
    val locations: () -> ArchiveLocations = ArchiveLocations.Companion::discover,
) {
    companion object {
        private fun picturesDirectory(): Path {
            val fallback = Path.of(System.getProperty("user.home"), "Pictures")
            return if (File.separatorChar == '\\') WindowsArchiveVolumes.pictures(fallback) else fallback
        }
    }
}
