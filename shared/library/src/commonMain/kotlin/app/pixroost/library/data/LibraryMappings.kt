package app.pixroost.library.data

import app.pixroost.database.dao.AssetCopyRow
import app.pixroost.database.dao.AssetFeedLocation
import app.pixroost.database.dao.AssetFeedSource
import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.entity.InstanceEntity
import app.pixroost.database.model.InstanceQuality
import app.pixroost.database.model.InstanceState
import app.pixroost.database.model.SourceStatus
import app.pixroost.library.domain.model.LibraryCopyAvailability
import app.pixroost.library.domain.model.LibraryCopyDetails
import app.pixroost.library.domain.model.LibraryCopyQuality
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.library.domain.model.LibraryLocation
import app.pixroost.library.domain.model.LibrarySourceSummary
import app.pixroost.sources.api.domain.model.MediaQuality
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import kotlin.time.Instant
import app.pixroost.database.model.MediaType as DbMediaType
import app.pixroost.database.model.SourceKind as DbSourceKind

internal object LibraryMappings {
    fun sourceKind(kind: SourceKind): DbSourceKind = when (kind) {
        SourceKind.DEVICE_GALLERY -> DbSourceKind.DEVICE_GALLERY
        SourceKind.YANDEX_DISK -> DbSourceKind.YANDEX_DISK
        SourceKind.DROPBOX -> DbSourceKind.DROPBOX
        SourceKind.ONEDRIVE -> DbSourceKind.ONEDRIVE
        SourceKind.WEBDAV -> DbSourceKind.WEBDAV
        SourceKind.GOOGLE_PHOTOS_PICKER -> DbSourceKind.GOOGLE_PHOTOS_PICKER
        SourceKind.GOOGLE_TAKEOUT -> DbSourceKind.GOOGLE_TAKEOUT
        SourceKind.LOCAL_FOLDER -> DbSourceKind.LOCAL_FOLDER
        SourceKind.PIXROOST_ARCHIVE -> DbSourceKind.PIXROOST_ARCHIVE
    }

    fun mediaType(type: MediaType): DbMediaType = when (type) {
        MediaType.PHOTO -> DbMediaType.PHOTO
        MediaType.VIDEO -> DbMediaType.VIDEO
        MediaType.LIVE_PHOTO -> DbMediaType.LIVE_PHOTO
    }

    fun mediaType(type: DbMediaType): MediaType = when (type) {
        DbMediaType.PHOTO -> MediaType.PHOTO
        DbMediaType.VIDEO -> MediaType.VIDEO
        DbMediaType.LIVE_PHOTO -> MediaType.LIVE_PHOTO
    }

    fun quality(quality: MediaQuality): InstanceQuality = when (quality) {
        MediaQuality.ORIGINAL -> InstanceQuality.ORIGINAL
        MediaQuality.REDUCED -> InstanceQuality.REDUCED
        MediaQuality.UNKNOWN -> InstanceQuality.UNKNOWN
    }

    fun location(row: AssetFeedLocation): LibraryLocation =
        LibraryLocation(row.sourceId, sourceKind(row.kind), row.title)

    fun sourceSummary(row: AssetFeedSource): LibrarySourceSummary =
        LibrarySourceSummary(row.sourceId, sourceKind(row.kind), row.title, row.itemCount)

    fun copyDetails(row: AssetCopyRow): LibraryCopyDetails = LibraryCopyDetails(
        instanceId = row.instanceId,
        sourceId = row.sourceId,
        sourceKind = sourceKind(row.sourceKind),
        sourceTitle = row.sourceTitle,
        fileName = row.fileName?.takeIf { name -> name.isNotBlank() && name.none { it in "/\\:" } },
        mimeType = row.mimeType,
        sizeBytes = row.sizeBytes,
        quality = when (row.quality) {
            InstanceQuality.ORIGINAL -> LibraryCopyQuality.Original
            InstanceQuality.REDUCED -> LibraryCopyQuality.Reduced
            InstanceQuality.UNKNOWN -> LibraryCopyQuality.Unknown
        },
        availability = when {
            row.state == InstanceState.MISSING -> LibraryCopyAvailability.Missing
            row.state == InstanceState.TRASHED -> LibraryCopyAvailability.Trashed
            row.sourceStatus == SourceStatus.DISABLED -> LibraryCopyAvailability.SourceUnavailable
            !row.isAccessible -> LibraryCopyAvailability.Inaccessible
            else -> LibraryCopyAvailability.Available
        },
    )

    private fun sourceKind(kind: DbSourceKind): SourceKind = when (kind) {
        DbSourceKind.DEVICE_GALLERY -> SourceKind.DEVICE_GALLERY
        DbSourceKind.YANDEX_DISK -> SourceKind.YANDEX_DISK
        DbSourceKind.DROPBOX -> SourceKind.DROPBOX
        DbSourceKind.ONEDRIVE -> SourceKind.ONEDRIVE
        DbSourceKind.WEBDAV -> SourceKind.WEBDAV
        DbSourceKind.GOOGLE_PHOTOS_PICKER -> SourceKind.GOOGLE_PHOTOS_PICKER
        DbSourceKind.GOOGLE_TAKEOUT -> SourceKind.GOOGLE_TAKEOUT
        DbSourceKind.LOCAL_FOLDER -> SourceKind.LOCAL_FOLDER
        DbSourceKind.PIXROOST_ARCHIVE -> SourceKind.PIXROOST_ARCHIVE
    }

    fun item(asset: AssetEntity, copy: InstanceEntity, locations: List<LibraryLocation>): LibraryItem = LibraryItem(
        assetId = asset.id,
        type = mediaType(asset.mediaType),
        takenAt = asset.takenAt?.let(Instant::fromEpochMilliseconds),
        width = asset.width,
        height = asset.height,
        durationMillis = asset.durationMs,
        bestCopy = RemoteRef(copy.sourceId, copy.remoteKey, copy.revision),
        locations = locations,
    )
}
