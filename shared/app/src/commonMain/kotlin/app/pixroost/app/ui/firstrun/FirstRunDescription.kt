package app.pixroost.app.ui.firstrun

import androidx.compose.runtime.Composable
import app.pixroost.app.resources.Res
import app.pixroost.app.resources.first_run_access_body
import app.pixroost.app.resources.first_run_denied_body
import app.pixroost.app.resources.first_run_images_and_selection
import app.pixroost.app.resources.first_run_images_only
import app.pixroost.app.resources.first_run_selection
import app.pixroost.app.resources.first_run_settings_body
import app.pixroost.app.resources.first_run_videos_and_selection
import app.pixroost.app.resources.first_run_videos_only
import app.pixroost.app.resources.first_run_welcome_body
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun firstRunDescription(step: FirstRunStep, partial: PartialGalleryAccess): String = stringResource(
    when (step) {
        FirstRunStep.Welcome -> Res.string.first_run_welcome_body

        FirstRunStep.Access -> Res.string.first_run_access_body

        FirstRunStep.Limited -> when (partial) {
            PartialGalleryAccess.Selected -> Res.string.first_run_selection
            PartialGalleryAccess.Photos -> Res.string.first_run_images_only
            PartialGalleryAccess.Videos -> Res.string.first_run_videos_only
            PartialGalleryAccess.PhotosAndSelectedVideos -> Res.string.first_run_images_and_selection
            PartialGalleryAccess.VideosAndSelectedPhotos -> Res.string.first_run_videos_and_selection
        }

        FirstRunStep.Denied -> Res.string.first_run_denied_body

        FirstRunStep.Settings -> Res.string.first_run_settings_body
    },
)
