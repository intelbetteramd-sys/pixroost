package app.pixroost.desktop.library

import app.pixroost.app.library.LibraryConnections
import app.pixroost.app.library.LibrarySourceConfig
import app.pixroost.app.library.LibrarySourceConfigs
import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus
import app.pixroost.sources.folder.data.FolderMediaSource
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

/** Folder registrations and root receipts. Called only by the desktop session's refresh worker. */
internal class DesktopFolderSources(
    database: PixroostDatabase,
    private val connections: LibraryConnections,
    private val dispatchers: DispatcherProvider,
    private val privateDirectory: Path,
) {
    private val dao = database.sourceDao()
    private val active = mutableMapOf<Long, FolderMediaSource>()

    suspend fun restore(): AppResult<Unit> {
        val folders = savedFolders().filter { it.status != SourceStatus.DISABLED }
        var result: AppResult<Unit> = AppResult.Success(Unit)
        for (row in folders) {
            val activation = appCatching({ StorageError() }) {
                activate(row, LibrarySourceConfigs.decode(row.configJson))
            }
            if (activation is AppResult.Failure) result = activation
        }
        return result
    }

    suspend fun connect(selected: Path) {
        val root = selected.toAbsolutePath().normalize()
        requireExternalFolder(root)
        require(Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) { "Folder unavailable" }
        val existing = savedFolders().firstOrNull {
            val decoded = appCatching({ StorageError() }) {
                configuredPath(LibrarySourceConfigs.decode(it.configJson))
            }
            decoded is AppResult.Success && decoded.value == root
        }
        val config = existing?.let { LibrarySourceConfigs.decode(it.configJson) }
            ?: LibrarySourceConfig(path = root.toString())
        val row = existing ?: SourceEntity(
            kind = SourceKind.LOCAL_FOLDER,
            title = root.fileName?.toString() ?: root.toString(),
            configJson = LibrarySourceConfigs.encode(config),
            status = SourceStatus.OK,
        ).let { it.copy(id = dao.insert(it)) }
        if (row.status == SourceStatus.DISABLED) dao.update(row.copy(status = SourceStatus.OK))
        activate(row, config)
    }

    suspend fun persistRoot(source: FolderMediaSource) {
        val identity = checkNotNull(source.attachedRootIdentity) { "Folder has no stable root identity" }
        val row = checkNotNull(dao.getById(source.id))
        check(row.status != SourceStatus.DISABLED) { "Source disabled during scan" }
        val config = LibrarySourceConfigs.decode(row.configJson)
        check(config.rootIdentity == null || config.rootIdentity == identity) { "Folder identity changed" }
        if (config.rootIdentity == null) {
            dao.update(row.copy(configJson = LibrarySourceConfigs.encode(config.copy(rootIdentity = identity))))
        }
    }

    suspend fun readyToWatch(): List<FolderMediaSource> =
        savedFolders().filter { it.status != SourceStatus.DISABLED }.mapNotNull { active[it.id] }

    private suspend fun savedFolders() = dao.getAll().filter { it.kind == SourceKind.LOCAL_FOLDER }

    private suspend fun activate(row: SourceEntity, config: LibrarySourceConfig) {
        if (row.id !in active) {
            val path = configuredPath(config)
            requireExternalFolder(path)
            val source = FolderMediaSource(row.id, path, dispatchers, config.rootIdentity)
            connections.activate(source)
            active[row.id] = source
        }
    }

    private fun configuredPath(config: LibrarySourceConfig): Path {
        val path = Path.of(checkNotNull(config.path))
        require(path.isAbsolute) { "Saved folder path must be absolute" }
        return path.normalize()
    }

    private fun requireExternalFolder(path: Path) {
        require(!privateDirectory.startsWith(path) && !path.startsWith(privateDirectory)) {
            "The library cannot index its own storage"
        }
    }
}
