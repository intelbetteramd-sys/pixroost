package app.pixroost.database.model

/** Feed predicates bound by name in the asset feed queries. */
enum class AssetFeedFilter {
    ALL,
    NOT_ON_COMPUTER,
    CLOUD_ONLY,
    VIDEOS,
    AT_SOURCE,
}
