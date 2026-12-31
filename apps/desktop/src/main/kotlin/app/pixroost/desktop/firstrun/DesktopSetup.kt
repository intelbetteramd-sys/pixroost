package app.pixroost.desktop.firstrun

import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.archive.ArchiveCheck
import app.pixroost.desktop.archive.DesktopArchive
import app.pixroost.desktop.firstrun.archive.ArchiveDraft
import app.pixroost.desktop.firstrun.data.SetupFolders
import app.pixroost.desktop.firstrun.data.SetupProgress
import app.pixroost.desktop.firstrun.ui.model.SetupState
import app.pixroost.desktop.firstrun.ui.model.SetupState.Notice
import app.pixroost.desktop.startup.DesktopStartup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.nio.file.Path

/** One bounded operation per user action. The scope belongs to the locked library runtime. */
internal class DesktopSetup(
    private val scope: CoroutineScope,
    initial: SetupStep,
    private val progress: SetupProgress,
    private val archive: DesktopArchive,
    private val folders: SetupFolders,
    startup: () -> DesktopStartup,
    suggest: suspend () -> ArchiveCheck.Ready? = archive::suggest,
) : SetupActions {
    private val steps = SetupTransitions(archive, folders, startup, suggest)
    private val current = MutableStateFlow(SetupState(initial))
    val state = current.asStateFlow()

    init {
        if (initial != SetupStep.Welcome && initial != SetupStep.Feed) {
            submit { steps.restore(it) }
        }
    }

    override fun next(skipFolders: Boolean) {
        if (!state.value.canAdvance) return
        submit { previous ->
            when (previous.step) {
                SetupStep.Welcome -> {
                    val draft = previous.copy(step = SetupStep.Archive)
                    if (draft.archive.path == null) steps.restore(draft) else draft
                }

                SetupStep.Archive -> steps.confirm(previous)

                SetupStep.Folders -> steps.connect(previous, skipFolders)

                SetupStep.Done -> steps.finish(previous)

                SetupStep.Feed -> previous
            }
        }
    }

    override fun back() = submit { previous ->
        when (previous.step) {
            SetupStep.Archive -> previous.copy(step = SetupStep.Welcome)
            SetupStep.Folders -> previous.copy(step = SetupStep.Archive)
            SetupStep.Done -> previous.copy(step = SetupStep.Folders)
            else -> previous
        }
    }

    override fun change(draft: ArchiveDraft) = edit { it.copy(archive = draft, notice = null) }

    override fun toggleStartup() = edit { it.copy(autoStart = !it.autoStart) }

    override fun toggleFolder(index: Int) = edit { previous ->
        previous.copy(
            folders = previous.folders.mapIndexed { position, item ->
                if (index == position && !item.connected) item.copy(checked = !item.checked) else item
            },
        )
    }

    override fun pickerFailed() = edit { it.copy(notice = Notice.Pick) }

    override fun pick(path: Path?) {
        if (path == null) return
        submit(Notice.Pick) { previous ->
            when (previous.step) {
                SetupStep.Archive -> {
                    val draft = previous.archive.copy(path = path, check = archive.inspect(path), answer = null)
                    previous.copy(archive = draft)
                }

                SetupStep.Folders -> {
                    val item = folders.candidate(path, checkNotNull(previous.archive.path))
                    val old = previous.folders.find { it.path == item.path }
                    if (old?.connected == true) {
                        previous
                    } else {
                        previous.copy(folders = previous.folders - listOfNotNull(old) + item)
                    }
                }

                else -> previous
            }
        }
    }

    private fun edit(action: (SetupState) -> SetupState) {
        val old = current.value
        if (!old.busy) current.compareAndSet(old, action(old))
    }

    private fun submit(error: Notice = Notice.Save, action: suspend (SetupState) -> SetupState) {
        val old = current.value
        if (old.busy || old.step == SetupStep.Feed || !current.compareAndSet(old, old.copy(busy = true))) return
        scope.launch {
            val result = appCatching({ StorageError() }) {
                val next = action(old.copy(notice = null))
                if (old.step != next.step) progress.save(next.step)
                next
            }
            current.value = result.getOrNull() ?: old.copy(notice = error)
        }
    }
}
