package app.pixroost.library.domain.model

/** Availability recorded in the index for an individual copy. */
enum class LibraryCopyAvailability {
    Available,
    Inaccessible,
    SourceUnavailable,
    Missing,
    Trashed,
}
