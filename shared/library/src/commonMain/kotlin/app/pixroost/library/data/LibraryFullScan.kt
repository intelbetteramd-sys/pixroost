package app.pixroost.library.data

import app.pixroost.database.entity.InstanceEntity
import app.pixroost.sources.api.domain.model.SourceMedia

/** Per collection, discarded on failure. Only changes that could replace visible items need staging. */
internal class LibraryFullScan(val seenAt: Long) {
    val seenKeys = mutableSetOf<String>()
    private val pending = mutableMapOf<String, SourceMedia>()
    val replacements: Collection<SourceMedia> get() = pending.values

    fun defer(media: SourceMedia, previous: InstanceEntity, changed: Boolean, reportedSha: ByteArray?): Boolean {
        val mayRegroup = reportedSha != null && previous.sha256 == null
        val replace = changed || mayRegroup || media.ref.key in pending
        if (replace) pending[media.ref.key] = media
        return replace
    }
}
