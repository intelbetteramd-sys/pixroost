package app.pixroost.desktop.firstrun.ui.model

import app.pixroost.desktop.archive.ArchiveCheck
import app.pixroost.desktop.firstrun.SetupStep
import app.pixroost.desktop.firstrun.archive.ArchiveDraft

internal data class SetupState(
    val step: SetupStep,
    val archive: ArchiveDraft = ArchiveDraft(),
    val folders: List<SetupFolder> = emptyList(),
    val startupAvailable: Boolean = false,
    val autoStart: Boolean = true,
    val busy: Boolean = false,
    val notice: Notice? = null,
    val pendingStep: SetupStep? = null,
) {
    enum class Notice { Save, Pick, Restore, Archive, Connect, Startup, Conflict, Handled }

    val editable get() = !busy && pendingStep == null

    val canAdvance: Boolean
        get() = !busy &&
            (
                pendingStep != null || step != SetupStep.Archive ||
                    (archive.check is ArchiveCheck.Ready && archive.layout != null)
                )

    override fun toString(): String = "SetupState(step=$step, busy=$busy, notice=$notice)"
}
