package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.TonalButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_open_settings
import app.pixroost.feature.library.resources.feed_retry
import app.pixroost.feature.library.resources.photo_grant
import app.pixroost.feature.library.resources.video_access
import app.pixroost.feature.library.resources.video_folder_unavailable
import app.pixroost.feature.library.resources.video_metadata
import app.pixroost.feature.library.resources.video_missing
import app.pixroost.feature.library.resources.video_playback
import app.pixroost.feature.library.resources.video_unsupported
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryVideoError(failure: LibraryVideoFailure, onRetry: () -> Unit) {
    val (message, action) = when (failure) {
        LibraryVideoFailure.ACCESS -> Res.string.video_access to Res.string.feed_open_settings

        LibraryVideoFailure.METADATA -> Res.string.video_metadata to Res.string.photo_grant

        LibraryVideoFailure.MISSING -> if (PixroostTokens.formFactor == PixroostFormFactor.Desktop) {
            Res.string.video_folder_unavailable to Res.string.feed_retry
        } else {
            Res.string.video_missing to null
        }

        LibraryVideoFailure.UNSUPPORTED -> Res.string.video_unsupported to null

        LibraryVideoFailure.PLAYBACK -> Res.string.video_playback to Res.string.feed_retry
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space12),
    ) {
        Text(
            stringResource(message),
            style = PixroostTokens.typography.body,
            color = PixroostTokens.colors.text,
            textAlign = TextAlign.Center,
        )
        if (action != null) {
            TonalButton(stringResource(action), onRetry, Modifier.testTag("library-video-retry"))
        }
    }
}
