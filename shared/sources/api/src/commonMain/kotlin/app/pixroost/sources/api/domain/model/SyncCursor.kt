package app.pixroost.sources.api.domain.model

/** Source-owned, persistable checkpoint. Its value can contain a private URL or token; never log it. */
data class SyncCursor(val sourceId: Long, val value: String) {
    init {
        require(sourceId > 0) { "Source ID must be positive" }
        require(value.isNotBlank()) { "Cursor must not be blank" }
    }

    override fun toString(): String = "SyncCursor(sourceId=$sourceId)"
}
