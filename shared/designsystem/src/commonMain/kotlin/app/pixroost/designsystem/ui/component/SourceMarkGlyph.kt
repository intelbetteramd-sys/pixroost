package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.LampMark
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.model.SourceMarkKind

@Composable
internal fun SourceMarkGlyph(kind: SourceMarkKind, color: Color, thumbnail: Boolean, desktop: Boolean) {
    when (kind) {
        SourceMarkKind.Yandex -> SourceMarkLetter(SourceMarkConstants.YANDEX_GLYPH, color, thumbnail, desktop)

        SourceMarkKind.Dropbox -> SourceMarkLetter(SourceMarkConstants.DROPBOX_GLYPH, color, thumbnail, desktop)

        SourceMarkKind.OneDrive -> SourceMarkLetter(SourceMarkConstants.ONEDRIVE_GLYPH, color, thumbnail, desktop)

        SourceMarkKind.WebDav -> SourceMarkLetter(SourceMarkConstants.WEBDAV_GLYPH, color, thumbnail, desktop)

        SourceMarkKind.GooglePhotos -> SourceMarkLetter(
            SourceMarkConstants.GOOGLE_PHOTOS_GLYPH,
            color,
            thumbnail,
            desktop,
        )

        SourceMarkKind.Phone -> SourceMarkIcon(SourceMarkConstants.PHONE_PATH, color, thumbnail)

        SourceMarkKind.Laptop -> SourceMarkIcon(SourceMarkConstants.LAPTOP_PATH, color, thumbnail)

        SourceMarkKind.Folder -> SourceMarkIcon(SourceMarkConstants.FOLDER_PATH, color, thumbnail)

        SourceMarkKind.Archive -> {
            val diameter = when {
                thumbnail -> SourceMarkConstants.LAMP_THUMBNAIL_SIZE
                desktop -> SourceMarkConstants.LAMP_DESKTOP_SIZE
                else -> SourceMarkConstants.LAMP_MOBILE_SIZE
            }
            LampMark(outline = PixroostTokens.colors.onLamp, modifier = Modifier.size(diameter.dp))
        }
    }
}
