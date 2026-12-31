package app.pixroost.desktop.firstrun

import app.pixroost.desktop.firstrun.archive.ArchiveDraft
import java.nio.file.Path

internal interface SetupActions {
    fun next(skipFolders: Boolean = false)
    fun back()
    fun change(draft: ArchiveDraft)
    fun toggleFolder(index: Int)
    fun toggleStartup()
    fun pick(path: Path?)
    fun pickerFailed()
}
