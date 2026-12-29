package app.pixroost.desktop.archive

import java.nio.file.Path

internal sealed interface ArchiveCheck {
    data object Cancelled : ArchiveCheck

    enum class Blocked : ArchiveCheck {
        INVALID_PATH,
        PRIVATE_STORAGE,
        UNAVAILABLE,
        NOT_WRITABLE,
        NO_SPACE,
        REPLACED,
    }

    /** The anchor is either the selected directory or the existing parent of a proposed folder. */
    class Ready(
        val path: Path,
        internal val anchor: Path,
        internal val identity: String,
        val usableBytes: Long,
        val nonEmpty: Boolean,
        val overlapsSource: Boolean,
        val detectedCloud: ArchiveCloud?,
    ) : ArchiveCheck {
        val needsCreation get() = anchor != path
        val lowSpace get() = usableBytes < LOW_SPACE_BYTES

        companion object {
            private const val LOW_SPACE_BYTES = 5_000_000_000L
        }
    }
}
