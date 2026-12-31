package app.pixroost.desktop.firstrun.archive

import java.text.NumberFormat
import java.util.ResourceBundle

internal fun freeSpace(bytes: Long, strings: ResourceBundle): String {
    val format = NumberFormat.getNumberInstance().apply {
        maximumFractionDigits = 1
        roundingMode = java.math.RoundingMode.DOWN
    }
    return when {
        bytes >= ArchiveConstants.GB -> strings.getString("gb").format(format.format(bytes / ArchiveConstants.GB))
        bytes >= ArchiveConstants.MB -> strings.getString("mb").format(format.format(bytes / ArchiveConstants.MB))
        else -> strings.getString("less")
    }
}
