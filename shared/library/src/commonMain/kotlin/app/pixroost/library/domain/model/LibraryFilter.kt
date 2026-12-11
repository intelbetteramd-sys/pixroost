package app.pixroost.library.domain.model

/** Selects logical items by media type or by their usable copies. */
sealed interface LibraryFilter {
    data object All : LibraryFilter
    data object NotOnComputer : LibraryFilter
    data object CloudOnly : LibraryFilter
    data object Videos : LibraryFilter

    data class AtSource(val sourceId: Long) : LibraryFilter {
        init {
            require(sourceId > 0) { "Source ID must be positive" }
        }
    }
}
