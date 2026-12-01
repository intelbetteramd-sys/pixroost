package app.pixroost.sources.api.domain.model

/** Owns a snapshot and exposes no mutable backing list, including on JVM platforms. */
internal class SourceSnapshotList<T>(values: List<T>) : AbstractList<T>() {
    private val snapshot = values.toList()

    override val size: Int get() = snapshot.size

    override fun get(index: Int): T = snapshot[index]
}
