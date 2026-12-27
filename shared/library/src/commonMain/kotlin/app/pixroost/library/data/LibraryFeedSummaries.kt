package app.pixroost.library.data

import app.pixroost.database.dao.AssetFeedDao
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone

/** Acquire only inside a reader transaction. A replacement load may overlap a cancelling one. */
internal class LibraryFeedSummaries(private val dao: AssetFeedDao, private val cacheCounts: Boolean) {
    private val mutex = Mutex()
    private var cached: LibraryDayCounts? = null

    suspend fun <T> read(
        timeZone: TimeZone,
        selection: LibraryFeedSelection,
        block: suspend LibraryDayCounts.() -> T,
    ): T {
        if (!cacheCounts) return LibraryDayCounts(dao, timeZone, selection).block()
        return mutex.withLock {
            val counts = cached?.takeIf { it.timeZone == timeZone && it.selection == selection }
                ?: LibraryDayCounts(dao, timeZone, selection).also { cached = it }
            counts.block()
        }
    }
}
