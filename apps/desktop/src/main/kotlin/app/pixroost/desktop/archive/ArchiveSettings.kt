package app.pixroost.desktop.archive

import java.nio.file.Path

/** Device-private intent, never proof that a file is safe to remove elsewhere. */
internal class ArchiveSettings(val path: Path, val identity: String, val layout: ArchiveLayout, val answer: Answer?) {
    sealed interface Answer {
        data object Local : Answer
        data object Unknown : Answer
        class Synced(val cloud: ArchiveCloud) : Answer
    }
}
