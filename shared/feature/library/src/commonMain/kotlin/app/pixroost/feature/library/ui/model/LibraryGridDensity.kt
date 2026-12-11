package app.pixroost.feature.library.ui.model

internal enum class LibraryGridDensity(val columns: Int) {
    Large(LibraryDensityConstants.LARGE_COLUMNS),
    Standard(LibraryDensityConstants.STANDARD_COLUMNS),
    Small(LibraryDensityConstants.SMALL_COLUMNS),
}
