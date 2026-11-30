package app.pixroost.designsystem.ui.model

import androidx.compose.runtime.Immutable

/** Display-ready source data; the feed owns indexing and count calculation. */
@Immutable
data class LibrarySourceOption(val id: String, val name: String, val count: Int) {
    init {
        require(count >= 0) { "Source count must be non-negative" }
    }
}
