package app.pixroost.sources.folder.data

import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes

internal class FolderFixture : AutoCloseable {
    private val ownedDirectory = Files.createTempDirectory("pixroost-folder-test-").toRealPath()
    val root: Path = Files.createDirectory(ownedDirectory.resolve("library"))
    val outside: Path = Files.createDirectory(ownedDirectory.resolve("outside"))

    fun write(relative: String, text: String): Path {
        val path = root.resolve(relative)
        Files.createDirectories(path.parent)
        return Files.writeString(path, text)
    }

    override fun close() {
        deleteEntry(ownedDirectory)
    }

    private fun deleteEntry(path: Path) {
        check(path.isAbsolute && path.normalize().startsWith(ownedDirectory))
        val attributes = Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
        if (attributes.isDirectory && !attributes.isSymbolicLink && !attributes.isOther) {
            Files.newDirectoryStream(path).use { entries ->
                entries.forEach(::deleteEntry)
            }
        }
        Files.delete(path)
    }
}
