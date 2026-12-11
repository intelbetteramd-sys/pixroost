package app.pixroost.feature.library.ui.component

import app.pixroost.designsystem.ui.model.SourceMarkKind
import app.pixroost.sources.api.domain.model.SourceKind

/** Source marks show the kind of copy used for the thumbnail. */
internal fun SourceKind.feedSourceMark(): SourceMarkKind = when (this) {
    SourceKind.DEVICE_GALLERY -> SourceMarkKind.Phone
    SourceKind.YANDEX_DISK -> SourceMarkKind.Yandex
    SourceKind.DROPBOX -> SourceMarkKind.Dropbox
    SourceKind.ONEDRIVE -> SourceMarkKind.OneDrive
    SourceKind.WEBDAV -> SourceMarkKind.WebDav
    SourceKind.GOOGLE_PHOTOS_PICKER, SourceKind.GOOGLE_TAKEOUT -> SourceMarkKind.GooglePhotos
    SourceKind.LOCAL_FOLDER -> SourceMarkKind.Folder
    SourceKind.PIXROOST_ARCHIVE -> SourceMarkKind.Laptop
}
