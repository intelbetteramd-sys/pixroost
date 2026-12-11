package app.pixroost.library.data

import app.pixroost.database.model.AssetFeedFilter
import app.pixroost.library.domain.model.LibraryFilter

internal data class LibraryFeedSelection(val kind: AssetFeedFilter, val sourceId: Long?) {
    constructor(filter: LibraryFilter) : this(
        kind = when (filter) {
            LibraryFilter.All -> AssetFeedFilter.ALL
            LibraryFilter.NotOnComputer -> AssetFeedFilter.NOT_ON_COMPUTER
            LibraryFilter.CloudOnly -> AssetFeedFilter.CLOUD_ONLY
            LibraryFilter.Videos -> AssetFeedFilter.VIDEOS
            is LibraryFilter.AtSource -> AssetFeedFilter.AT_SOURCE
        },
        sourceId = (filter as? LibraryFilter.AtSource)?.sourceId,
    )
}
