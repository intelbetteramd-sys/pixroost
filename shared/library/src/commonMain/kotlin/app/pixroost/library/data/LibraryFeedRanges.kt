package app.pixroost.library.data

import app.pixroost.database.PixroostDatabase
import app.pixroost.database.entity.AssetEntity
import app.pixroost.library.domain.model.LibraryCursor

internal class LibraryFeedRanges(database: PixroostDatabase) {
    private val dao = database.assetFeedDao()
    private val previous = database.assetFeedPreviousDao()

    suspend fun readNewer(limit: Int, before: LibraryCursor, selection: LibraryFeedSelection): List<AssetEntity> {
        val (filter, sourceId) = selection
        val takenAt = before.takenAt?.toEpochMilliseconds()
        val same = previous.getSameDateNewer(limit, takenAt, before.assetId, filter, sourceId)
        val remaining = limit - same.size
        return when {
            remaining == 0 -> same
            takenAt == null -> same + previous.getOldestDated(remaining, filter, sourceId)
            else -> same + previous.getDatedNewer(remaining, takenAt, filter, sourceId)
        }
    }

    suspend fun readAfter(limit: Int, cursor: LibraryCursor?, selection: LibraryFeedSelection): List<AssetEntity> {
        val takenAt = cursor?.takenAt?.toEpochMilliseconds()
        return when {
            cursor == null -> dao.getFeedPage(limit, selection.kind, selection.sourceId)

            takenAt == null -> dao.getUndatedFeedPageAfter(limit, cursor.assetId, selection.kind, selection.sourceId)

            else -> {
                val sameDate =
                    dao.getSameDateFeedPageAfter(limit, takenAt, cursor.assetId, selection.kind, selection.sourceId)
                if (sameDate.size < limit) {
                    sameDate + readBefore(limit - sameDate.size, takenAt, selection)
                } else {
                    sameDate
                }
            }
        }
    }

    suspend fun readBefore(limit: Int, before: Long, selection: LibraryFeedSelection): List<AssetEntity> {
        val dated = dao.getDatedFeedPageBefore(limit, before, selection.kind, selection.sourceId)
        return if (dated.size < limit) {
            dated + dao.getUndatedFeedPage(limit - dated.size, selection.kind, selection.sourceId)
        } else {
            dated
        }
    }
}
