package app.pixroost.desktop.firstrun.ui.model

import app.pixroost.desktop.library.DesktopFolderSources
import java.nio.file.Path

internal data class SetupFolder(
    val path: Path,
    val pending: DesktopFolderSources.Selection? = null,
    val checked: Boolean = true,
    val synced: Boolean = false,
) {
    val connected get() = pending == null
    override fun toString(): String = "SetupFolder(connected=$connected)"
}
