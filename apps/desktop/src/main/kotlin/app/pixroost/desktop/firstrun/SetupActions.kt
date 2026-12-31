package app.pixroost.desktop.firstrun

import app.pixroost.desktop.firstrun.archive.ArchiveDraft
import app.pixroost.desktop.firstrun.ui.model.SetupState

internal interface SetupActions {
    fun next(expected: SetupState, skipFolders: Boolean = false)
    fun back()
    fun change(draft: ArchiveDraft)
    fun toggleFolder(index: Int)
    fun toggleStartup()
    fun pick(choice: SetupSelection?)
    fun pickerFailed()
}
