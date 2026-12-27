package app.pixroost.sources.api.domain.model

/**
 * One ordered page of a finite synchronization cycle. Commit its cursor only with its data.
 * Only the final successful page has [isComplete]. A failed or cancelled FULL scan cannot establish absence.
 * A non-final cursor can be a transient page token. Only the final cursor may be saved for another cycle.
 * FULL pages carry an inventory, not removals; DELTA removals only update the index, never delete user files.
 * ACCESSIBLE_ONLY cannot establish absence even when the visible inventory is complete.
 */
class ChangeBatch(
    val sourceId: Long,
    val mode: SyncMode,
    upserts: List<SourceMedia>,
    removed: List<RemoteRef>,
    val nextCursor: SyncCursor?,
    val isComplete: Boolean,
    val coverage: InventoryCoverage = InventoryCoverage.COMPLETE,
) {
    val upserts: List<SourceMedia> = SourceSnapshotList(upserts)
    val removed: List<RemoteRef> = SourceSnapshotList(removed)

    init {
        require(sourceId > 0) { "Source ID must be positive" }
        require(this.upserts.all { it.ref.sourceId == sourceId }) { "Items must belong to the batch source" }
        require(this.removed.all { it.sourceId == sourceId }) { "Removals must belong to the batch source" }
        require(nextCursor == null || nextCursor.sourceId == sourceId) { "Cursor must belong to the batch source" }
        require(isComplete || nextCursor != null) { "An intermediate page needs a resume cursor" }
        require(mode != SyncMode.FULL || this.removed.isEmpty()) { "A full inventory cannot imply removals" }
        require(coverage != InventoryCoverage.ACCESSIBLE_ONLY || this.removed.isEmpty()) {
            "A limited inventory cannot imply removals"
        }
    }

    fun copy(
        sourceId: Long = this.sourceId,
        mode: SyncMode = this.mode,
        upserts: List<SourceMedia> = this.upserts,
        removed: List<RemoteRef> = this.removed,
        nextCursor: SyncCursor? = this.nextCursor,
        isComplete: Boolean = this.isComplete,
        coverage: InventoryCoverage = this.coverage,
    ): ChangeBatch = ChangeBatch(sourceId, mode, upserts, removed, nextCursor, isComplete, coverage)

    override fun equals(other: Any?): Boolean = other is ChangeBatch &&
        sourceId == other.sourceId && mode == other.mode && upserts == other.upserts &&
        removed == other.removed && nextCursor == other.nextCursor && isComplete == other.isComplete &&
        coverage == other.coverage

    override fun hashCode(): Int = listOf(sourceId, mode, upserts, removed, nextCursor, isComplete, coverage).hashCode()

    override fun toString(): String = "ChangeBatch(sourceId=$sourceId, mode=$mode, isComplete=$isComplete)"
}
