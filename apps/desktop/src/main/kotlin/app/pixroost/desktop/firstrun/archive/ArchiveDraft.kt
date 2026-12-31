package app.pixroost.desktop.firstrun.archive

import app.pixroost.desktop.archive.ArchiveCheck
import app.pixroost.desktop.archive.ArchiveLayout
import app.pixroost.desktop.archive.ArchiveSettings
import java.nio.file.Path

internal data class ArchiveDraft(
    val path: Path? = null,
    val check: ArchiveCheck? = null,
    val kind: ArchiveLayout.Kind = ArchiveLayout.Kind.YEAR_MONTH,
    val template: String = java.util.ResourceBundle.getBundle("setup_archive").getString("defaultTemplate"),
    val answer: ArchiveSettings.Answer? = null,
) {
    val layout: ArchiveLayout? = when (kind) {
        ArchiveLayout.Kind.CUSTOM -> ArchiveLayout.custom(template)
        else -> ArchiveLayout.preset(kind)
    }

    override fun toString(): String = "ArchiveDraft(kind=$kind)"
}
