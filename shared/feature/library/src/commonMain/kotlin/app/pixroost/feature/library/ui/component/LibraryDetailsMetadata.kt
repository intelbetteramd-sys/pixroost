package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_date_unknown
import app.pixroost.feature.library.resources.feed_live_photo
import app.pixroost.feature.library.resources.feed_photo
import app.pixroost.feature.library.resources.feed_video
import app.pixroost.feature.library.resources.where_capture_date
import app.pixroost.feature.library.resources.where_dimensions
import app.pixroost.feature.library.resources.where_dimensions_unknown
import app.pixroost.library.domain.model.LibraryAssetDetails
import app.pixroost.sources.api.domain.model.MediaType
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryDetailsMetadata(details: LibraryAssetDetails, modifier: Modifier = Modifier) {
    val colors = PixroostTokens.colors
    val typography = PixroostTokens.typography
    val filename = details.copies.firstOrNull { it.fileName != null }?.fileName
    val fallback = when (details.type) {
        MediaType.PHOTO -> Res.string.feed_photo
        MediaType.VIDEO -> Res.string.feed_video
        MediaType.LIVE_PHOTO -> Res.string.feed_live_photo
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space4)) {
        Text(filename ?: stringResource(fallback), style = typography.bodyStrong, color = colors.text)
        val local = details.takenAt?.toLocalDateTime(TimeZone.currentSystemDefault())
        Text(
            if (local == null) {
                stringResource(Res.string.feed_date_unknown)
            } else {
                stringResource(Res.string.where_capture_date, LibraryDateText.day(local.date), local.time.toString())
            },
            style = typography.caption,
            color = colors.textSecondary,
        )
        val width = details.width?.takeIf { it > 0 }
        val height = details.height?.takeIf { it > 0 }
        Text(
            if (width != null && height != null) {
                stringResource(Res.string.where_dimensions, width, height)
            } else {
                stringResource(Res.string.where_dimensions_unknown)
            },
            style = typography.caption,
            color = colors.textSecondary,
        )
    }
}
