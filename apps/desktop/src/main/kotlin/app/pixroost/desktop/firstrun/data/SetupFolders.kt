package app.pixroost.desktop.firstrun.data

import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.archive.ArchiveCheck
import app.pixroost.desktop.archive.ArchiveMounts
import app.pixroost.desktop.firstrun.SetupSelection
import app.pixroost.desktop.firstrun.ui.model.SetupFolder
import app.pixroost.desktop.library.DesktopFolderSources
import app.pixroost.sources.folder.data.FolderMediaSource

/** Identity and the archive boundary are rechecked when returning from an earlier step. */
internal class SetupFolders(
    private val sources: DesktopFolderSources,
    private val connect: suspend (List<DesktopFolderSources.Selection>) -> Boolean,
    private val environment: SetupEnvironment,
) {
    suspend fun load(previous: List<SetupFolder>, archive: ArchiveCheck.Ready): List<SetupFolder> {
        val existing = registered()
        val mounts = ArchiveMounts.system()
        val remaining = previous.mapNotNull { item ->
            when {
                item.connected || existing.any { it.sameDirectory(item) } -> null
                item.path == archive.path || item.identity == archive.identity -> null
                mounts.overlaps(item.path, archive.path) -> item.copy(checked = false)
                else -> item
            }
        }
        if (previous.isNotEmpty() || existing.isNotEmpty()) return existing + remaining
        val proposal = appCatching({ StorageError() }) {
            environment.pictures()?.let { candidate(SetupSelection.capture(it), archive, automatic = true) }
        }.getOrNull()
        return listOfNotNull(proposal)
    }

    suspend fun add(
        current: List<SetupFolder>,
        choice: SetupSelection,
        archive: ArchiveCheck.Ready,
    ): List<SetupFolder> {
        val item = candidate(choice, archive, automatic = false)
        val old = current.firstOrNull { it.sameDirectory(item) }
        if (old?.connected == true && old.identity != null) {
            check(old.identity == choice.id)
            if (DesktopFolderSources.Selection(old.path, old.identity).available()) return current
        }
        return current.filterNot { it.sameDirectory(item) } + item
    }

    private suspend fun candidate(
        choice: SetupSelection,
        archive: ArchiveCheck.Ready,
        automatic: Boolean,
    ): SetupFolder {
        val selection = sources.capture(choice.path)
        check(selection.identity == choice.id && FolderMediaSource.selectedRootIdentity(selection.root) == choice.id)
        check(selection.root != archive.path && choice.id != archive.identity)
        val synced = environment.cloud(selection.root) != null
        val overlap = ArchiveMounts.system().overlaps(selection.root, archive.path)
        return SetupFolder(selection.root, selection, !automatic || !(overlap || synced), synced)
    }

    suspend fun apply(choices: List<SetupFolder>): List<SetupFolder> {
        val batch = choices.filter { it.checked }.mapNotNull { it.pending }.distinctBy { it.identity }
        if (batch.isNotEmpty()) check(connect(batch))
        return registered()
    }

    private suspend fun registered() = sources.connectedSelections().map {
        SetupFolder(it.root, identity = it.identity.takeIf(String::isNotEmpty))
    }
}
