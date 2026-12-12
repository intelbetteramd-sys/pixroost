package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.ui.component.SourceMark
import app.pixroost.designsystem.ui.model.SourceMarkKind
import app.pixroost.sources.api.domain.model.SourceKind

/** Index presence does not authorize the yellow keeper mark. */
@Composable
internal fun LibraryCopySourceMark(kind: SourceKind, modifier: Modifier = Modifier) {
    val mark = when (kind) {
        SourceKind.DEVICE_GALLERY -> SourceMarkKind.Phone
        SourceKind.YANDEX_DISK -> SourceMarkKind.Yandex
        SourceKind.DROPBOX -> SourceMarkKind.Dropbox
        SourceKind.ONEDRIVE -> SourceMarkKind.OneDrive
        SourceKind.WEBDAV -> SourceMarkKind.WebDav
        SourceKind.GOOGLE_PHOTOS_PICKER, SourceKind.GOOGLE_TAKEOUT -> SourceMarkKind.GooglePhotos
        SourceKind.LOCAL_FOLDER -> SourceMarkKind.Folder
        SourceKind.PIXROOST_ARCHIVE -> SourceMarkKind.Laptop
    }
    SourceMark(mark, modifier)
}
