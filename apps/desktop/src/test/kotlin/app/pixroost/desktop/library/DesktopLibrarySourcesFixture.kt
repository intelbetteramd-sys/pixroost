package app.pixroost.desktop.library

import app.pixroost.app.library.LibraryConnections
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.applyPixroostDefaults
import app.pixroost.database.pixroostDatabaseBuilder
import app.pixroost.sources.folder.data.FolderMediaSource
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import javax.imageio.ImageIO

internal class DesktopLibrarySourcesFixture : AutoCloseable {
    private val directory = Files.createTempDirectory("pixroost-folder-registration-").toRealPath()
    private val dispatchers = DefaultDispatcherProvider
    val privateDirectory: Path = Files.createDirectory(directory.resolve("private"))
    val root: Path = Files.createDirectory(directory.resolve("pictures"))

    fun writePhoto(name: String) {
        val image = BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB)
        check(ImageIO.write(image, "png", root.resolve(name).toFile()))
    }

    fun replaceRootWithEmptyFolder() {
        Files.move(root, directory.resolve("original-pictures"))
        Files.createDirectory(root)
    }

    fun restoreOriginalRoot() {
        Files.move(root, directory.resolve("replacement-pictures"))
        Files.move(directory.resolve("original-pictures"), root)
    }

    suspend fun <T> withSession(block: suspend Session.() -> T): T {
        val database = pixroostDatabaseBuilder(privateDirectory.toFile()).applyPixroostDefaults(dispatchers).build()
        try {
            val connections = LibraryConnections(database, dispatchers)
            val folders = DesktopFolderSources(database, connections, dispatchers, privateDirectory)
            return Session(database, connections, folders).block()
        } finally {
            database.close()
        }
    }

    override fun close() {
        Files.walk(directory).use { entries ->
            entries.sorted(Comparator.reverseOrder()).forEach { path -> Files.delete(path) }
        }
    }

    class Session(
        val database: PixroostDatabase,
        val connections: LibraryConnections,
        val folders: DesktopFolderSources,
    ) {
        suspend fun refresh() {
            connections.refresh(
                beforePage = { source -> folders.persistRoot(source as FolderMediaSource) },
                afterScan = { source -> folders.persistRoot(source as FolderMediaSource) },
            )
        }
    }
}
