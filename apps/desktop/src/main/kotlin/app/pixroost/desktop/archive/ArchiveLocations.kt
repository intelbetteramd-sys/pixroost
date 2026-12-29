package app.pixroost.desktop.archive

import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path

/** Enumerate local candidate paths only when first-run setup asks for a suggestion. */
internal class ArchiveLocations(val candidates: List<Path>, val fallback: Path?) {
    companion object {
        private const val NAME = "Pixroost"
        private const val DEVICE = 2
        private const val ROOT = 3
        private const val MOUNT = 4

        fun discover(): ArchiveLocations {
            val home = Path.of(System.getProperty("user.home"))
            val pictures = home.resolve("Pictures")
            return when {
                System.getProperty("os.name").startsWith("Windows") -> windows(pictures)
                System.getProperty("os.name").startsWith("Linux") -> linux(pictures)
                else -> ArchiveLocations(emptyList(), pictures.resolve(NAME))
            }
        }

        private fun windows(fallback: Path): ArchiveLocations {
            val pictures = WindowsArchiveVolumes.pictures(fallback)
            val fixed = FileSystems.getDefault().rootDirectories.filter(WindowsArchiveVolumes::internal)
            val paths = fixed.map { root ->
                val photos = root.resolve("Фото")
                when {
                    root == pictures.root -> pictures
                    Files.isDirectory(photos) -> photos
                    else -> root
                }.resolve(NAME)
            }
            return ArchiveLocations(paths, fallback.resolve(NAME).takeIf { fallback.root in fixed })
        }

        private fun linux(pictures: Path): ArchiveLocations {
            val lines = appCatching {
                Files.readAllLines(Path.of("/proc/self/mountinfo"))
            }.getOrNull().orEmpty()
            return linuxMounts(pictures, lines, ::internalDevice)
        }

        /** Check the mount containing the actual destination, including nested and remote mounts. */
        internal fun linuxMounts(pictures: Path, lines: List<String>, internal: (String) -> Boolean): ArchiveLocations {
            val mounts = lines.mapNotNull { line ->
                val fields = line.split(' ', limit = MOUNT + 2)
                if (fields.size <= MOUNT || !fields[MOUNT].startsWith('/')) return@mapNotNull null
                val mount = Path.of(fields[MOUNT].replace("\\040", " ").replace("\\134", "\\"))
                mount to (fields[ROOT] == "/" && internal(fields[DEVICE]))
            }.toMap()
            fun volume(path: Path) = mounts.keys.filter { path.startsWith(it) }.maxByOrNull { it.nameCount }

            val preferred = pictures.resolve(NAME)
            val homeMount = volume(preferred)
            val candidates = mounts.filterValues { it }.keys.mapNotNull { mount ->
                when {
                    mount == homeMount -> preferred
                    pictures.startsWith(mount) -> null
                    else -> mount.resolve(NAME).takeIf { volume(it) == mount }
                }
            }
            return ArchiveLocations(candidates, preferred.takeIf { homeMount != null && mounts[homeMount] == true })
        }

        private fun internalDevice(id: String): Boolean = appCatching {
            val device = Path.of("/sys/dev/block", id).toRealPath()
            val disk = if (Files.exists(device.resolve("partition"))) device.parent else device
            !disk.toString().contains("/usb") && Files.readString(disk.resolve("removable")).trim() == "0"
        }.getOrNull() == true
    }
}
