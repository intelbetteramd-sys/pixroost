package app.pixroost.sources.api.domain.model

/** FULL is a source inventory; DELTA contains explicit additions, modifications and removals. */
enum class SyncMode {
    FULL,
    DELTA,
}
