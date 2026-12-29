package app.pixroost.desktop.archive

/** Keep the last confirmed settings available even when the disk has been disconnected. */
internal class ArchiveProfile(val settings: ArchiveSettings, val check: ArchiveCheck) {
    val cloud: ArchiveCloud?
        get() = (check as? ArchiveCheck.Ready)?.detectedCloud
            ?: (settings.answer as? ArchiveSettings.Answer.Synced)?.cloud
    val needsCloudQuestion: Boolean
        get() = check is ArchiveCheck.Ready && check.detectedCloud == null && settings.answer == null
}
