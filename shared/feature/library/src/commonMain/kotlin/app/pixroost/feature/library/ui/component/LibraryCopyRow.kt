package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.library.domain.model.LibraryCopyAvailability
import app.pixroost.library.domain.model.LibraryCopyDetails

@Composable
internal fun LibraryCopyRow(copy: LibraryCopyDetails, modifier: Modifier = Modifier) {
    val colors = PixroostTokens.colors
    val typography = PixroostTokens.typography
    Row(
        modifier.fillMaxWidth().heightIn(
            min = LibraryDetailsConstants.COPY_ROW_HEIGHT,
        ).padding(vertical = PixroostSpacing.space8)
            .testTag("where-copy-${copy.instanceId}"),
        horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space12),
        verticalAlignment = Alignment.Top,
    ) {
        LibraryCopySourceMark(copy.sourceKind)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space4)) {
            Text(copy.sourceTitle, style = typography.bodyStrong, color = colors.text)
            copy.fileName?.takeIf {
                it.isNotBlank()
            }?.let { Text(it, style = typography.caption, color = colors.textSecondary) }
            Text(
                listOfNotNull(
                    LibraryCopyLabels.quality(copy.quality),
                    LibraryCopyLabels.size(copy.sizeBytes),
                    copy.mimeType,
                )
                    .joinToString(" · "),
                style = typography.caption,
                color = colors.textSecondary,
            )
            Text(
                LibraryCopyLabels.availability(copy.availability),
                style = typography.caption,
                color = colors.textSecondary,
            )
        }
    }
}
