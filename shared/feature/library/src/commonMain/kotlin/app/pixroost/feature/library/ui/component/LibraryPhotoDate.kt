package app.pixroost.feature.library.ui.component

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.photo_taken_at
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

@Composable
internal fun LibraryPhotoDate(takenAt: Instant?) {
    val local = takenAt?.toLocalDateTime(TimeZone.currentSystemDefault()) ?: return
    Text(
        stringResource(Res.string.photo_taken_at, LibraryDateText.day(local.date), local.time.toString()),
        color = PixroostTokens.colors.textSecondary,
        style = PixroostTokens.typography.caption,
    )
}
