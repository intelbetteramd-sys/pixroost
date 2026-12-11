package app.pixroost.sources.previews.domain

/** The active source registry. A connection has one stable instance and a source ID is never reused. */
fun interface PreviewSourceResolver {
    /** Returns the current instance, or null when the source is disabled or disconnected. */
    suspend fun resolve(sourceId: Long): PreviewSource?
}
