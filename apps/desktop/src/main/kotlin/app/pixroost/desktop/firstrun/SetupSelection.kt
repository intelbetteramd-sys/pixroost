package app.pixroost.desktop.firstrun

import app.pixroost.sources.folder.data.ArchiveDirectoryIdentity
import java.nio.file.Path

internal class SetupSelection private constructor(val path: Path, val id: String) {
    companion object {
        fun capture(path: Path) = SetupSelection(path, ArchiveDirectoryIdentity.approvedId(path))
    }
}
