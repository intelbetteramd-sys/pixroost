package app.pixroost.designsystem.ui.model

/** A single active feed filter. Selecting a place replaces any other filter. */
sealed interface LibraryFilter {
    data object All : LibraryFilter

    data object NotOnComputer : LibraryFilter

    data object CloudOnly : LibraryFilter

    data object Videos : LibraryFilter

    data class AtSource(val sourceId: String) : LibraryFilter
}
