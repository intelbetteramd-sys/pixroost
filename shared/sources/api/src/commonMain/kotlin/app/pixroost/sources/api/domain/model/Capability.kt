package app.pixroost.sources.api.domain.model

/** Supported read operations and metadata, not current permission or cleanup authorization. */
enum class Capability {
    READ,
    THUMBNAILS,
    DELTA,
    QUOTA,
    HASH_MD5,
    HASH_SHA256,
}
