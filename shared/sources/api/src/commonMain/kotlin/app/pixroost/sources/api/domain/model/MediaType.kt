package app.pixroost.sources.api.domain.model

/** Logical kind of a source item; an item still represents one physical copy, not a merged asset. */
enum class MediaType {
    PHOTO,
    VIDEO,
    LIVE_PHOTO,
}
