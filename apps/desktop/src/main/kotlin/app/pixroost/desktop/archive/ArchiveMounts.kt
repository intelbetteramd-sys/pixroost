package app.pixroost.desktop.archive

import java.nio.file.Files
import java.nio.file.Path

/** Snapshot for one inspection. A bind mount hides the ancestors above its filesystem root. */
internal class ArchiveMounts private constructor(private val mounts: Map<Path, Volume>) {
    private class Volume(val device: String, val root: Path)

    fun containing(path: Path): Path? = mounts.keys.filter { path.startsWith(it) }.maxByOrNull { it.nameCount }

    fun roots(internal: (String) -> Boolean): Set<Path> = mounts.filterValues {
        it.root.nameCount == 0 && internal(it.device)
    }.keys

    fun overlaps(first: Path, second: Path): Boolean = contains(first, second) || contains(second, first)

    fun contains(parent: Path, child: Path): Boolean {
        if (child.startsWith(parent)) return true
        val from = location(parent)
        val to = location(child)
        return from != null && to != null && from.device == to.device && to.root.startsWith(from.root)
    }

    private fun location(path: Path): Volume? = containing(path)?.let { mount ->
        val volume = mounts.getValue(mount)
        Volume(volume.device, volume.root.resolve(mount.relativize(path)))
    }

    companion object {
        private const val DEVICE = 2
        private const val ROOT = 3
        private const val MOUNT = 4
        val empty = ArchiveMounts(emptyMap())

        fun system(): ArchiveMounts = if (System.getProperty("os.name").startsWith("Linux")) {
            parse(Files.readAllLines(Path.of("/proc/self/mountinfo"))).also { check(it.mounts.isNotEmpty()) }
        } else {
            empty
        }

        fun parse(lines: List<String>): ArchiveMounts = ArchiveMounts(
            lines.mapNotNull { line ->
                val fields = line.split(' ', limit = MOUNT + 2)
                if (fields.size <= MOUNT || !fields[ROOT].startsWith('/')) return@mapNotNull null
                path(fields[MOUNT]) to Volume(fields[DEVICE], path(fields[ROOT]))
            }.toMap(),
        )

        private fun path(value: String): Path = Path.of(
            value.replace("\\040", " ").replace("\\011", "\t").replace("\\012", "\n").replace("\\134", "\\"),
        )
    }
}
