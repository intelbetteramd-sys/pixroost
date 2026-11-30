package app.pixroost.sources.api.domain.model

/** Storage usage in bytes. Usage may exceed a provider's current quota after a plan downgrade. */
data class SourceQuota(val totalBytes: Long, val usedBytes: Long) {
    init {
        require(totalBytes >= 0 && usedBytes >= 0) { "Quota values must be non-negative" }
    }
}
