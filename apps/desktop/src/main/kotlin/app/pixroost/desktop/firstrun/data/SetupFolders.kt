package app.pixroost.desktop.firstrun.data

import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.archive.ArchiveClouds
import app.pixroost.desktop.archive.WindowsArchiveVolumes
import app.pixroost.desktop.firstrun.ui.model.SetupFolder
import app.pixroost.desktop.library.DesktopFolderSources
import app.pixroost.sources.folder.data.FolderMediaSource
import java.io.File
import java.nio.file.Path

/** Previewing a folder pins its identity. Only the refresh worker registers approved folders. */
internal class SetupFolders(
    private val sources: DesktopFolderSources,
    private val connect: suspend (DesktopFolderSources.Selection) -> Boolean,
    private val pictures: () -> Path? = ::picturesDirectory,
) {
    suspend fun load(previous: List<SetupFolder>, archive: Path): List<SetupFolder> {
        val existing = sources.connectedPaths().map { SetupFolder(it) }
        val remaining = previous.filterNot { it.connected }.filter { item -> existing.none { it.path == item.path } }
        if (previous.isNotEmpty() || existing.isNotEmpty()) return existing + remaining
        val proposal = appCatching({ StorageError() }) {
            pictures()?.let { candidate(it, archive, automatic = true) }
        }.getOrNull()
        return listOfNotNull(proposal)
    }

    suspend fun candidate(path: Path, archive: Path, automatic: Boolean = false): SetupFolder {
        val selection = sources.capture(path)
        check(FolderMediaSource.selectedRootIdentity(selection.root) == selection.identity)
        check(selection.root != archive)
        val synced = ArchiveClouds.detect(selection.root) != null
        val overlap = selection.root.startsWith(archive) || archive.startsWith(selection.root)
        return SetupFolder(selection.root, selection, !automatic || !(overlap || synced), synced)
    }

    suspend fun apply(choices: List<SetupFolder>): List<SetupFolder> {
        for (item in choices) {
            if (item.checked && item.pending != null) check(connect(item.pending))
        }
        return sources.connectedPaths().map { SetupFolder(it) }
    }

    companion object {
        private fun picturesDirectory(): Path {
            val fallback = Path.of(System.getProperty("user.home"), "Pictures")
            return if (File.separatorChar == '\\') WindowsArchiveVolumes.pictures(fallback) else fallback
        }
    }
}
