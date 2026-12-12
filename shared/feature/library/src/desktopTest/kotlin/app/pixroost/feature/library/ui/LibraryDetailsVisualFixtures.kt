package app.pixroost.feature.library.ui

import app.pixroost.feature.library.ui.model.LibraryDetailsState
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryAssetDetails
import app.pixroost.library.domain.model.LibraryCopyAvailability
import app.pixroost.library.domain.model.LibraryCopyDetails
import app.pixroost.library.domain.model.LibraryCopyQuality
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryItem

/** Synthetic metadata paired with the approved feed drawings; never personal files. */
internal object LibraryDetailsVisualFixtures {
    val feed: LibraryFeedState = LibraryVisualFixtures.state(LibraryFilter.All)
    private val item: LibraryItem = feed.groups.first().items.first()
    val state: LibraryDetailsState = LibraryDetailsState(
        selectedItem = item,
        details = LibraryAssetDetails(
            item.assetId,
            item.type,
            item.takenAt,
            4032,
            3024,
            item.durationMillis,
            copies = item.locations.mapIndexed { index, place ->
                LibraryCopyDetails(
                    instanceId = index + 1L,
                    sourceId = place.sourceId,
                    sourceKind = place.kind,
                    sourceTitle = place.title,
                    fileName = "IMG_2041.jpg",
                    mimeType = "image/jpeg",
                    sizeBytes = if (place.sourceId == item.bestCopy.sourceId) 4_928_307 else null,
                    quality = if (place.sourceId ==
                        item.bestCopy.sourceId
                    ) {
                        LibraryCopyQuality.Original
                    } else {
                        LibraryCopyQuality.Unknown
                    },
                    availability = LibraryCopyAvailability.Available,
                )
            } + LibraryCopyDetails(
                instanceId = 99, sourceId = item.locations.first().sourceId,
                sourceKind = item.locations.first().kind, sourceTitle = item.locations.first().title,
                fileName = "IMG_2041-copy.jpg", mimeType = "image/jpeg", sizeBytes = null,
                quality = LibraryCopyQuality.Reduced, availability = LibraryCopyAvailability.Inaccessible,
            ),
            previewItem = item,
        ),
    )
}
