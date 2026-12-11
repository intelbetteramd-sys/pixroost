package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_video
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.milliseconds

@Composable
internal fun LibraryVideoBadge(durationMillis: Long?, modifier: Modifier = Modifier) {
    val label = durationMillis?.takeIf { it >= 0 }?.milliseconds?.toComponents { hours, minutes, seconds, _ ->
        val minutesText = minutes.toString().padStart(2, '0')
        val secondsText = seconds.toString().padStart(2, '0')
        if (hours > 0) "$hours:$minutesText:$secondsText" else "$minutes:$secondsText"
    } ?: stringResource(Res.string.feed_video)
    Text(
        label,
        modifier = modifier.background(LibraryThumbnailColors.videoBackground, PixroostTokens.shapes.plate)
            .padding(horizontal = PixroostSpacing.space4),
        color = LibraryThumbnailColors.background,
        style = PixroostTokens.typography.caption,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
