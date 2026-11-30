package app.pixroost.sources.api.domain.model

/** An opaque item key in one connected source, optionally pinned to a provider revision. Never log its key. */
data class RemoteRef(val sourceId: Long, val key: String, val revision: String? = null) {
    init {
        require(sourceId > 0) { "Source ID must be positive" }
        require(key.isNotBlank()) { "Remote key must not be blank" }
    }

    override fun toString(): String = "RemoteRef(sourceId=$sourceId)"
}
