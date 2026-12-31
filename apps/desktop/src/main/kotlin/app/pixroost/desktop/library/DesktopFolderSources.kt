package app.pixroost.desktop.library

import app.pixroost.app.library.LibraryConnections
import app.pixroost.app.library.LibrarySourceConfig
import app.pixroost.app.library.LibrarySourceConfigs
import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus
import app.pixroost.sources.folder.data.FolderMediaSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Path

/** The refresh worker owns mutations. Setup and archive checks read snapshots directly from the DAO. */
internal class DesktopFolderSources(
    database: PixroostDatabase,
    private val connections: LibraryConnections,
    private val dispatchers: DispatcherProvider,
    private val privateDirectory: Path,
    private val savedIdentity: suspend (Path) -> String = FolderMediaSource.Companion::selectedRootIdentity,
) {
    private val dao = database.sourceDao()
    private val active = mutableMapOf<Long, FolderMediaSource>()
    private val unresolved = MutableStateFlow(false)
    val needsReconnection = unresolved.asStateFlow()

    suspend fun restore(): AppResult<Unit> {
        dao.recoverInterruptedSyncs()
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

    class Selection(val root: Path, val identity: String) {
        suspend fun available(read: suspend (Path) -> String = FolderMediaSource.Companion::selectedRootIdentity) =
            appCatching({ StorageError() }) { read(root) }.getOrNull() == identity

        constructor(config: LibrarySourceConfig) : this(
            Path.of(checkNotNull(config.path)).normalize(),
            config.rootIdentity.orEmpty().ifBlank { "" },
        ) {
            require(root.isAbsolute) { "Saved folder path must be absolute" }
        }
    }

    private class Registration(val row: SourceEntity) {
        val config = LibrarySourceConfigs.decode(row.configJson)
        val selection = Selection(config)

        suspend fun reusable(root: Path, read: suspend (Path) -> String) =
            row.status != SourceStatus.DISABLED && (selection.root == root || selection.available(read))

        fun updated(root: Path, encoded: String): SourceEntity {
            val status = if (row.status == SourceStatus.DISABLED) SourceStatus.OK else row.status
            val oldName = selection.root.fileName?.toString()
            val name = if (row.title == oldName) root.fileName?.toString() ?: row.title else row.title
            return row.copy(configJson = encoded, status = status, title = name)
        }
    }

    fun capture(selected: Path): Selection {
        val root = selected.toAbsolutePath().normalize()
        requireExternalFolder(root)
        return Selection(root, FolderMediaSource.approvedDirectoryId(root))
    }

    suspend fun connect(selected: Path) = connect(capture(selected))

    suspend fun connect(selection: Selection) {
        val root = selection.root
        val identity = selection.identity
        requireExternalFolder(root)
        check(FolderMediaSource.selectedRootIdentity(root) == identity) {
            "Selected folder changed before registration"
        }
        val registrations = savedFolders().mapNotNull { row ->
            appCatching({ StorageError() }) { Registration(row) }.getOrNull()
        }
        val samePath = registrations.firstOrNull { it.selection.root == root }
        val pinned = samePath?.selection?.identity
        check(pinned.isNullOrBlank() || pinned == identity) {
            "A different folder requires a separate source"
        }
        // A bind mount can expose the same directory under another name. Keep the active watcher on its saved path.
        val sameRoot = registrations.firstOrNull { it.selection.identity == identity }
        if (sameRoot != null && sameRoot.reusable(root, savedIdentity)) {
            activate(sameRoot.row, sameRoot.config)
            return
        }
        val match = sameRoot ?: samePath
        val config = (match?.config ?: LibrarySourceConfig()).copy(path = root.toString(), rootIdentity = identity)
        val encoded = LibrarySourceConfigs.encode(config)
        val row = if (match == null) {
            val source = SourceEntity(
                kind = SourceKind.LOCAL_FOLDER,
                title = root.fileName?.toString() ?: root.toString(),
                configJson = encoded,
                status = SourceStatus.OK,
            )
            source.copy(id = dao.insert(source))
        } else {
            val updated = match.updated(root, encoded)
            if (updated != match.row) dao.update(updated)
            updated
        }
        activate(row, config, replace = match != null && match.selection.root != root)
    }

    suspend fun persistRoot(source: FolderMediaSource) {
        val identity = checkNotNull(source.attachedRootIdentity) { "Folder has no stable root identity" }
        val row = checkNotNull(dao.getById(source.id))
        check(row.status != SourceStatus.DISABLED) { "Source disabled during scan" }
        val config = LibrarySourceConfigs.decode(row.configJson)
        check(config.rootIdentity == identity) { "Folder identity changed" }
    }

    suspend fun readyToWatch(): List<FolderMediaSource> {
        val enabled = savedFolders().filter { it.status != SourceStatus.DISABLED }
        val sources = enabled.mapNotNull { active[it.id] }
        // A successful scan of another folder must not hide a failed restoration.
        unresolved.value = sources.size != enabled.size
        return sources
    }

    /** Read registrations directly, including disconnected roots, without touching worker-owned maps. */
    suspend fun connectedSelections(): List<Selection> = savedFolders().filter { it.status != SourceStatus.DISABLED }
        .map { Registration(it).selection }

    suspend fun connectedPaths(): List<Path> = connectedSelections().map { it.root }

    private suspend fun savedFolders() = dao.getAll().filter { it.kind == SourceKind.LOCAL_FOLDER }

    private suspend fun activate(row: SourceEntity, config: LibrarySourceConfig, replace: Boolean = false) {
        if (replace || row.id !in active) {
            val path = Selection(config).root
            requireExternalFolder(path)
            check(!config.rootIdentity.isNullOrBlank()) { "Select the folder again to confirm its identity" }
            val source = FolderMediaSource(row.id, path, dispatchers, config.rootIdentity)
            connections.activate(source)
            active[row.id] = source
        }
    }

    private fun requireExternalFolder(path: Path) {
        require(!privateDirectory.startsWith(path) && !path.startsWith(privateDirectory)) {
            "The library cannot index its own storage"
        }
    }
}
