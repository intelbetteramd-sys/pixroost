package app.pixroost.feature.library.ui

import app.pixroost.feature.library.data.LibraryFeedDataSource
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.library.domain.model.LibraryQuery

/** Neighbours come from the index. Only the return target needs to be in the loaded grid window. */
internal class LibraryFeedPhotos(private val data: LibraryFeedDataSource, val reveal: (LibraryItem) -> Unit) {
    fun neighbours(item: LibraryItem, filter: LibraryFilter) =
        data.observePhotoNeighbours(LibraryCursor(item.takenAt, item.assetId), LibraryQuery(filter))
}
