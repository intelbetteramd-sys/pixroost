package app.pixroost.sources.folder.data

import kotlinx.coroutines.ensureActive
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime
import kotlin.coroutines.CoroutineContext

internal class NioFolderBoundary(private val root: Path, private val context: CoroutineContext) {
    private val initialRoot = inspectDirectory(root)
    val rootIdentity: String? get() = initialRoot.ancestry.last().fileId

    fun verifyRoot() {
        if (directory(root) != initialRoot) throw NoSuchFileException(null)
    }

    fun directory(path: Path): Directory {
        if (!path.startsWith(root)) throw NoSuchFileException(null)
        val directory = inspectDirectory(path)
        if (!directory.realPath.startsWith(initialRoot.realPath) ||
            directory.ancestry.take(initialRoot.ancestry.size) != initialRoot.ancestry
        ) {
            throw NoSuchFileException(null)
        }
        return directory
    }

    fun file(path: Path): File {
        if (path == root || !path.startsWith(root)) throw NoSuchFileException(null)
        val parent = directory(path.parent)
        val attributes = attributes(path)
        if (!attributes.isRegularFile || isExcluded(attributes)) throw NoSuchFileException(null)
        return File(
            parent = parent,
            key = relativeKey(path, parent),
            fileId = FolderFileIdentity.read(path, attributes),
            size = attributes.size(),
            createdAt = attributes.creationTime(),
            modifiedAt = attributes.lastModifiedTime(),
        )
    }

    private fun relativeKey(path: Path, parent: Directory): String {
        val realPath = path.toRealPath(LinkOption.NOFOLLOW_LINKS)
        if (realPath.parent != parent.realPath) throw NoSuchFileException(null)
        val relative = initialRoot.realPath.relativize(realPath)
        val key = relative.toString()
        if (root.fileSystem.getPath(key) != relative) throw NoSuchFileException(null)
        return key
    }

    fun attributes(path: Path): BasicFileAttributes {
        context.ensureActive()
        return Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
    }

    fun isExcluded(attributes: BasicFileAttributes): Boolean = attributes.isSymbolicLink || attributes.isOther

    private fun inspectDirectory(path: Path): Directory {
        val ancestry = mutableListOf<DirectoryIdentity>()
        var modifiedAt: FileTime? = null
        for (component in generateSequence(path) { it.parent }.toList().asReversed()) {
            val attributes = attributes(component)
            if (!attributes.isDirectory || isExcluded(attributes)) throw NoSuchFileException(null)
            ancestry += DirectoryIdentity(FolderFileIdentity.read(component, attributes), attributes.creationTime())
            modifiedAt = attributes.lastModifiedTime()
        }
        return Directory(path.toRealPath(LinkOption.NOFOLLOW_LINKS), ancestry, checkNotNull(modifiedAt))
    }

    internal data class Directory(val realPath: Path, val ancestry: List<DirectoryIdentity>, val modifiedAt: FileTime)

    internal data class DirectoryIdentity(val fileId: String?, val createdAt: FileTime)

    internal data class File(
        val parent: Directory,
        val key: String,
        val fileId: String?,
        val size: Long,
        val createdAt: FileTime,
        val modifiedAt: FileTime,
    )
}
