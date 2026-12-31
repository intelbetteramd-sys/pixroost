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

    override fun next(expected: SetupState, skipFolders: Boolean) {
        if (!expected.canAdvance || (skipFolders && expected.step != SetupStep.Folders)) return
        submit(expected = expected) { previous ->
            if (previous.pendingStep != null) {
                return@submit previous.copy(step = previous.pendingStep, pendingStep = null)
            }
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
        if (previous.pendingStep != null) return@submit previous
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

    override fun pick(choice: SetupSelection?) {
        if (choice == null || !state.value.editable) return
        val path = choice.path
        submit(Notice.Pick) { previous ->
            when (previous.step) {
                SetupStep.Archive -> {
                    val check = archive.inspect(path)
                    val valid = check !is ArchiveCheck.Ready || (!check.needsCreation && check.identity == choice.id)
                    val draft = previous.archive.copy(
                        path = path,
                        check = if (valid) check else ArchiveCheck.Blocked.REPLACED,
                        answer = null,
                    )
                    previous.copy(archive = draft)
                }

                SetupStep.Folders -> {
                    val ready = checkNotNull(previous.archive.check as? ArchiveCheck.Ready)
                    previous.copy(folders = folders.add(previous.folders, choice, ready))
                }

                else -> previous
            }
        }
    }

    private fun edit(action: (SetupState) -> SetupState) {
        val old = current.value
        if (old.editable) current.compareAndSet(old, action(old))
    }

    private fun submit(
        error: Notice = Notice.Save,
        expected: SetupState = current.value,
        action: suspend (SetupState) -> SetupState,
    ) {
        if (expected.busy || expected.step == SetupStep.Feed) return
        if (!current.compareAndSet(expected, expected.copy(busy = true))) return
        scope.launch {
            val next = appCatching({ StorageError() }) { action(expected.copy(notice = null)) }.getOrNull()
            current.value = when {
                next == null -> expected.copy(notice = error)
                next.step == expected.step && expected.pendingStep == null -> next
                else -> checkpoint(next)
            }
        }
    }

    private fun checkpoint(next: SetupState): SetupState {
        val saved = appCatching({ StorageError() }) { progress.save(next.step) }
        if (saved.getOrNull() != null) return next
        // Effects have already committed. A retry must only record the step, never replay them.
        return next.copy(
            step = if (next.step == SetupStep.Feed) SetupStep.Done else next.step,
            startupAvailable = next.startupAvailable && next.step != SetupStep.Feed,
            pendingStep = next.step,
            notice = Notice.Save,
        )
    }
}
