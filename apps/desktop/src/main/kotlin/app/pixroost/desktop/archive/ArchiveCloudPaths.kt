package app.pixroost.desktop.archive

import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes

/** Per detection, so drive mappings and mounts are not cached across archive selections. */
internal class ArchiveCloudPaths(
    val home: Path,
    private val mounts: ArchiveMounts = ArchiveMounts.empty,
    private val local: (Path) -> Boolean,
) {
    fun canProbe(path: Path): Boolean = path.isAbsolute && !path.toString().startsWith("\\\\") && local(path)

    fun contains(root: Path?, target: Path): Boolean =
        root != null && (mounts.contains(root, target) || canonical(root)?.let { mounts.contains(it, target) } == true)

    fun canonical(directory: Path): Path? = try {
        if (canProbe(directory)) resolve(directory, ArchiveCloudConstants.MAX_LINKS) else null
    } catch (_: IOException) {
        null
    }

    // Check each link destination before asking the OS to follow it, including links in parent directories.
    private fun resolve(directory: Path, remaining: Int): Path? {
        var current = directory.root
        for (part in directory) {
            current = current.resolve(part)
            val attributes = Files.readAttributes(current, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            if (attributes.isSymbolicLink) {
                val destination = current.resolveSibling(Files.readSymbolicLink(current))
                val next = destination.resolve(current.relativize(directory)).normalize()
                return if (remaining > 0 && canProbe(next)) resolve(next, remaining - 1) else null
            }
        }
        return current.toRealPath()
    }

    companion object {
        fun system(home: Path, windows: Boolean): ArchiveCloudPaths = if (windows) {
            val drives = mutableMapOf<Path, Boolean>()
            ArchiveCloudPaths(home) { path -> drives.getOrPut(path.root) { WindowsCloudRoots.localDrive(path.root) } }
        } else {
            val excluded = try {
                excludedMounts(Files.readAllLines(Path.of("/proc/self/mounts")))
            } catch (_: IOException) {
                listOf(home.root)
            }
            ArchiveCloudPaths(home, ArchiveMounts.system()) { path -> excluded.none { path.startsWith(it) } }
        }

        internal fun excludedMounts(lines: List<String>): List<Path> = lines.mapNotNull { line ->
            val fields = line.split(' ')
            val type = fields.getOrNull(ArchiveCloudConstants.MOUNT_TYPE)
            if (type == null || type in ArchiveCloudConstants.localFileSystems) return@mapNotNull null
            val mount = fields[1].replace("\\040", " ").replace("\\011", "\t").replace("\\012", "\n")
            Path.of(mount.replace("\\134", "\\"))
        }
    }
}
