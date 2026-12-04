package app.pixroost.library.data

import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.entity.InstanceEntity
import app.pixroost.database.model.InstanceQuality
import app.pixroost.library.domain.model.LibraryItem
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

    fun quality(quality: MediaQuality): InstanceQuality = when (quality) {
        MediaQuality.ORIGINAL -> InstanceQuality.ORIGINAL
        MediaQuality.REDUCED -> InstanceQuality.REDUCED
        MediaQuality.UNKNOWN -> InstanceQuality.UNKNOWN
    }

    fun item(asset: AssetEntity, copy: InstanceEntity): LibraryItem = LibraryItem(
        assetId = asset.id,
        type = when (asset.mediaType) {
            DbMediaType.PHOTO -> MediaType.PHOTO
            DbMediaType.VIDEO -> MediaType.VIDEO
            DbMediaType.LIVE_PHOTO -> MediaType.LIVE_PHOTO
        },
        takenAt = asset.takenAt?.let(Instant::fromEpochMilliseconds),
        width = asset.width,
        height = asset.height,
        durationMillis = asset.durationMs,
        bestCopy = RemoteRef(copy.sourceId, copy.remoteKey, copy.revision),
    )
}
