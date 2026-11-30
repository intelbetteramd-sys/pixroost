package app.pixroost.designsystem.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.SourceMark
import app.pixroost.designsystem.ui.model.SourceMarkKind

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MarksCatalog() {
    val colors = PixroostTokens.colors
    val caption = PixroostTokens.typography.caption
    val formFactor = PixroostTokens.formFactor
    val sources = SourceMarkKind.entries.filter {
        it != SourceMarkKind.Folder || formFactor == PixroostFormFactor.Desktop
    }

    Column(
        modifier = Modifier.padding(PixroostSpacing.space16),
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space16),
    ) {
        MarksCatalogBadges()

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space12),
            verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
        ) {
            for (kind in sources) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SourceMark(kind)
                    val label = when (kind) {
                        SourceMarkKind.Yandex -> MarksCatalogConstants.YANDEX_LABEL
                        SourceMarkKind.Dropbox -> MarksCatalogConstants.DROPBOX_LABEL
                        SourceMarkKind.OneDrive -> MarksCatalogConstants.ONEDRIVE_LABEL
                        SourceMarkKind.WebDav -> MarksCatalogConstants.WEBDAV_LABEL
                        SourceMarkKind.GooglePhotos -> MarksCatalogConstants.GOOGLE_PHOTOS_LABEL
                        SourceMarkKind.Phone -> MarksCatalogConstants.PHONE_LABEL
                        SourceMarkKind.Laptop -> MarksCatalogConstants.LAPTOP_LABEL
                        SourceMarkKind.Archive -> MarksCatalogConstants.ARCHIVE_LABEL
                        SourceMarkKind.Folder -> MarksCatalogConstants.FOLDER_LABEL
                    }
                    Text(label, color = colors.text, style = caption)
                }
            }
        }

        Row(
            modifier = Modifier
                .background(colors.textSecondary, PixroostTokens.shapes.small)
                .padding(PixroostSpacing.space8),
            horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
        ) {
            for (kind in sources) {
                SourceMark(kind, thumbnail = true)
            }
        }
    }
}
