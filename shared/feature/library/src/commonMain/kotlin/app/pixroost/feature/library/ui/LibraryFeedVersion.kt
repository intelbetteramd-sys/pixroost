package app.pixroost.feature.library.ui

import app.pixroost.feature.library.data.LibraryFeedDataSource
import app.pixroost.feature.library.ui.model.LibraryFeedState
import kotlinx.datetime.TimeZone

/** Reuse a reader only when its saved window and the transaction still describe the same index. */
internal class LibraryFeedVersion(private val revision: Long, private val reader: LibraryFeedDataSource) {
    companion object {
        suspend fun read(
            data: LibraryFeedDataSource,
            previous: LibraryFeedVersion?,
            load: LibraryFeedLoad,
            timeZone: TimeZone,
            base: LibraryFeedState,
            window: LibraryFeedWindow,
        ): LibraryFeedRead = data.readSnapshot {
            val current = data.revision()
            val reuse = load is LibraryFeedLoad.Extend && previous?.revision == current
            val version = if (reuse) checkNotNull(previous) else LibraryFeedVersion(current, data.forVersion())
            val request = if (reuse) load else load.revalidate(base, window)
            request.read(version.reader, timeZone, base, window).copy(version = version)
        }
    }
}
