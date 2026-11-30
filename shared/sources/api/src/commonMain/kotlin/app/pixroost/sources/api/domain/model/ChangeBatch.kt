package app.pixroost.sources.api.domain.model

/**
 * One ordered page of a finite synchronization cycle. Commit its cursor only with its data.
 * Only the final successful page has [isComplete]. A failed or cancelled FULL scan cannot establish absence.
 * FULL pages carry an inventory, not removals; DELTA removals only update the index, never delete user files.
 */
data class ChangeBatch(
    val sourceId: Long,
    val mode: SyncMode,
    val upserts: List<SourceMedia>,
    val removed: List<RemoteRef>,
    val nextCursor: SyncCursor?,
    val isComplete: Boolean,
) {
    init {
        require(sourceId > 0) { "Source ID must be positive" }
        require(upserts.all { it.ref.sourceId == sourceId }) { "Items must belong to the batch source" }
        require(removed.all { it.sourceId == sourceId }) { "Removals must belong to the batch source" }
        require(nextCursor == null || nextCursor.sourceId == sourceId) { "Cursor must belong to the batch source" }
        require(isComplete || nextCursor != null) { "An intermediate page needs a resume cursor" }
        require(mode != SyncMode.FULL || removed.isEmpty()) { "A full inventory cannot imply removals" }
    }

    override fun toString(): String = "ChangeBatch(sourceId=$sourceId, mode=$mode, isComplete=$isComplete)"
}
