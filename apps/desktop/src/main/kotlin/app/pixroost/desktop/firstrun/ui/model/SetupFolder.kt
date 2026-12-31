package app.pixroost.desktop.firstrun.ui.model

import app.pixroost.desktop.library.DesktopFolderSources
import java.nio.file.Path

internal data class SetupFolder(
    val path: Path,
    val pending: DesktopFolderSources.Selection? = null,
    val checked: Boolean = true,
    val synced: Boolean = false,
    val identity: String? = pending?.identity,
) {
    val connected get() = pending == null
    fun sameDirectory(other: SetupFolder): Boolean =
        path == other.path || (identity != null && identity == other.identity)
    override fun toString(): String = "SetupFolder(connected=$connected)"
}
