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
            val windows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
            var cloud = false
            val chain = generateSequence(path) { it.parent }.toList().asReversed().map { part ->
                currentCoroutineContext().ensureActive()
                val attributes = Files.readAttributes(part, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
                require(attributes.isDirectory && !attributes.isSymbolicLink)
                val id = if (windows) {
                    WindowsFileIdentity.archiveDirectory(part) { cloud = true }
                } else {
                    require(!attributes.isOther)
                    attributes.fileKey()?.toString()
                }
                checkNotNull(id?.takeIf { it.isNotBlank() })
            }
            return ArchiveDirectoryIdentity(chain, cloud)
        }

        // Only IO_REPARSE_TAG_CLOUD and its 15 documented variants. Never junctions, links or unknown tags.
        internal fun cloudTag(tag: UInt): Boolean =
            tag and WindowsFileIdentityConstants.CLOUD_VARIANT.inv() == WindowsFileIdentityConstants.CLOUD_TAG
    }
}
