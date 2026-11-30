package app.pixroost.sources.api.domain.model

/** Connector kinds, independent of Room's persisted enum and platform SDK types. */
enum class SourceKind {
    DEVICE_GALLERY,
    YANDEX_DISK,
    DROPBOX,
    ONEDRIVE,
    WEBDAV,
    GOOGLE_PHOTOS_PICKER,
    GOOGLE_TAKEOUT,
    LOCAL_FOLDER,
    PIXROOST_ARCHIVE,
}
