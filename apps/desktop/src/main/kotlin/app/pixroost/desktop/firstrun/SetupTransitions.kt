package app.pixroost.desktop.firstrun

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.archive.ArchiveCheck
import app.pixroost.desktop.archive.ArchiveLayout
import app.pixroost.desktop.archive.DesktopArchive
import app.pixroost.desktop.firstrun.archive.ArchiveDraft
import app.pixroost.desktop.firstrun.data.SetupFolders
import app.pixroost.desktop.firstrun.data.SetupProgress
import app.pixroost.desktop.firstrun.ui.model.SetupState
import app.pixroost.desktop.firstrun.ui.model.SetupState.Notice
import app.pixroost.desktop.startup.DesktopStartup

internal class SetupTransitions(
    private val archive: DesktopArchive,
    private val folders: SetupFolders,
    private val startup: () -> DesktopStartup,
    private val suggest: suspend () -> ArchiveCheck.Ready?,
) {
    suspend fun restore(previous: SetupState): SetupState {
        val result = archive.restore()
        val saved = result.getOrNull()
        if (saved == null) {
            val option = if (result is AppResult.Success) suggest() else null
            return previous.copy(
                step = SetupStep.Archive,
                archive = ArchiveDraft(option?.path, option),
                notice = Notice.Restore.takeIf { result is AppResult.Failure },
            )
        }
        val config = saved.settings
        val custom = config.layout.takeIf { it.kind == ArchiveLayout.Kind.CUSTOM }?.template
        val draft = ArchiveDraft(
            config.path,
            saved.check,
            config.layout.kind,
            custom ?: previous.archive.template,
            config.answer,
        )
        val step = if (saved.check is ArchiveCheck.Ready) previous.step else SetupStep.Archive
        val restored = previous.copy(step = step, archive = draft)
        return if (step == SetupStep.Archive) restored else loadFolders(restored)
    }

    private suspend fun loadFolders(previous: SetupState): SetupState = previous.copy(
        folders = folders.load(previous.folders, checkNotNull(previous.archive.check as? ArchiveCheck.Ready)),
        startupAvailable = startup().available,
    )

    suspend fun confirm(previous: SetupState): SetupState {
        val draft = previous.archive
        val ready = draft.check as? ArchiveCheck.Ready ?: return previous
        val result = archive.confirm(ready, checkNotNull(draft.layout), draft.answer)
        return if (result is AppResult.Success) {
            restore(previous.copy(step = SetupStep.Folders))
        } else {
            previous.copy(archive = draft.copy(check = null), notice = Notice.Archive)
        }
    }

    suspend fun connect(previous: SetupState, skip: Boolean): SetupState {
        val result = appCatching({ StorageError() }) {
            folders.apply(if (skip) emptyList() else previous.folders)
        }
        val connected = result.getOrNull()
        return if (connected != null) {
            previous.copy(step = SetupStep.Done, folders = connected)
        } else {
            loadFolders(previous).copy(notice = Notice.Connect)
        }
    }

    suspend fun finish(previous: SetupState): SetupState {
        val saved = archive.restore().getOrNull()
        if (saved?.check !is ArchiveCheck.Ready) return restore(previous.copy(step = SetupStep.Archive))
        val notice = if (previous.startupAvailable) {
            when (startup().finishFirstRun(previous.autoStart)) {
                DesktopStartup.Result.Enabled, DesktopStartup.Result.Disabled -> null
                DesktopStartup.Result.Conflict -> Notice.Conflict
                DesktopStartup.Result.AlreadyHandled -> Notice.Handled
                else -> Notice.Startup
            }
        } else {
            null
        }
        return if (notice == null) {
            previous.copy(step = SetupStep.Feed)
        } else {
            previous.copy(
                startupAvailable = false,
                notice = notice,
            )
        }
    }
}
