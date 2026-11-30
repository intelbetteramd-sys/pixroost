package app.pixroost.designsystem.ui.model

import androidx.compose.runtime.Immutable

/** Display-ready status of phone auto-archive, never a claim about all cloud-only media. */
@Immutable
sealed interface ArchiveStatusState {
    val title: String
    val description: String

    data class Verified(override val title: String, override val description: String) : ArchiveStatusState

    data class Waiting(override val title: String, override val description: String, val progress: Float? = null) :
        ArchiveStatusState {
        init {
            require(progress == null || progress in 0f..1f) { "Progress must be within 0..1" }
        }
    }

    data class Paused(override val title: String, override val description: String) : ArchiveStatusState

    data class Off(override val title: String, override val description: String, val enableLabel: String) :
        ArchiveStatusState
}
