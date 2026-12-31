package app.pixroost.sources.folder.data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes

/** For the archive picker only. The scanner still refuses every Windows reparse point. */
class ArchiveDirectoryIdentity private constructor(private val chain: List<String>, val cloud: Boolean) {
    val id: String get() = chain.last()

    fun includes(directory: ArchiveDirectoryIdentity): Boolean = directory.id in chain

    companion object {
        suspend fun inspect(path: Path): ArchiveDirectoryIdentity {
            require(path.isAbsolute && path == path.normalize())
            var cloud = false
            val chain = generateSequence(path) { it.parent }.toList().asReversed().map { part ->
                currentCoroutineContext().ensureActive()
                directoryId(part) { cloud = true }
            }
            return ArchiveDirectoryIdentity(chain, cloud)
        }

        /** Pin the leaf on the chooser's approval event. Verify the whole chain on I/O afterwards. */
        fun approvedId(path: Path): String = directoryId(path) {}

        private fun directoryId(path: Path, onCloud: () -> Unit): String {
            val attributes = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            require(attributes.isDirectory && !attributes.isSymbolicLink)
            val id = if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
                WindowsFileIdentity.archiveDirectory(path, onCloud)
            } else {
                require(!attributes.isOther)
                attributes.fileKey()?.toString()
            }
            return checkNotNull(id?.takeIf { it.isNotBlank() })
        }

        // Only IO_REPARSE_TAG_CLOUD and its 15 documented variants. Never junctions, links or unknown tags.
        internal fun cloudTag(tag: UInt): Boolean =
            tag and WindowsFileIdentityConstants.CLOUD_VARIANT.inv() == WindowsFileIdentityConstants.CLOUD_TAG
    }
}
