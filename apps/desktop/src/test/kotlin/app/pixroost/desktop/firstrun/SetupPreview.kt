package app.pixroost.desktop.firstrun

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pixroost.desktop.archive.ArchiveCheck
import app.pixroost.desktop.archive.ArchiveCloud
import app.pixroost.desktop.firstrun.archive.ArchiveDraft
import app.pixroost.desktop.firstrun.ui.model.SetupFolder
import app.pixroost.desktop.firstrun.ui.model.SetupState
import app.pixroost.desktop.library.DesktopFolderSources
import java.nio.file.Path

internal class SetupPreview : SetupActions {
    private val photos = Path.of("Pictures")
    private val path = photos.resolve("Pixroost")
    var state by mutableStateOf(SetupState(SetupStep.Welcome))
    var picked = false

    fun archive(warning: Boolean = false): SetupState {
        val cloud = ArchiveCloud.ONEDRIVE.takeIf { warning }
        val bytes = if (warning) 3_000_000_000 else 812_000_000_000
        val check = ArchiveCheck.Ready(path, path, "archive", bytes, warning, false, cloud)
        return SetupState(SetupStep.Archive, ArchiveDraft(path, check))
    }

    fun folders() = archive().copy(
        step = SetupStep.Folders,
        folders = listOf(
            SetupFolder(photos, DesktopFolderSources.Selection(photos, "photos")),
            SetupFolder(Path.of("OneDrive/2026"), DesktopFolderSources.Selection(photos, "drive"), false, true),
        ),
    )

    fun done() = archive().copy(
        step = SetupStep.Done,
        folders = listOf(SetupFolder(photos)),
        startupAvailable = true,
    )

    override fun change(draft: ArchiveDraft) {
        state = state.copy(archive = draft)
    }

    override fun next(expected: SetupState, skipFolders: Boolean) = Unit
    override fun back() = Unit
    override fun toggleFolder(index: Int) = Unit
    override fun toggleStartup() {
        state = state.copy(autoStart = !state.autoStart)
    }

    override fun pick(choice: SetupSelection?) {
        picked = true
    }

    override fun pickerFailed() = error("Unexpected picker failure")
}
