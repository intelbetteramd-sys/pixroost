package app.pixroost.app.ui.firstrun

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.app.resources.Res
import app.pixroost.app.resources.first_run_add_more
import app.pixroost.app.resources.first_run_change
import app.pixroost.app.resources.first_run_copies
import app.pixroost.app.resources.first_run_copies_body
import app.pixroost.app.resources.first_run_feed
import app.pixroost.app.resources.first_run_feed_body
import app.pixroost.app.resources.first_run_files
import app.pixroost.app.resources.first_run_photos
import app.pixroost.app.resources.first_run_private
import app.pixroost.app.resources.first_run_private_body
import app.pixroost.app.resources.first_run_read
import app.pixroost.app.resources.first_run_select
import app.pixroost.app.resources.first_run_storage
import app.pixroost.app.resources.first_run_visible_copies
import app.pixroost.designsystem.theme.PixroostSpacing
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FirstRunPoints(step: FirstRunStep, canSelect: Boolean, permissionGroup: GalleryPermissionGroup) {
    val welcome = step == FirstRunStep.Welcome
    val gap = if (welcome) PixroostSpacing.space16 else PixroostSpacing.space12
    val top = if (welcome) PixroostSpacing.space24 else PixroostSpacing.space16
    Column(
        modifier = Modifier.padding(top = top),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        when (step) {
            FirstRunStep.Welcome -> {
                FirstRunPoint(
                    stringResource(Res.string.first_run_feed_body),
                    stringResource(Res.string.first_run_feed),
                    FirstRunConstants.PHOTO,
                )
                FirstRunPoint(
                    stringResource(Res.string.first_run_copies_body),
                    stringResource(Res.string.first_run_copies),
                    FirstRunConstants.COPIES,
                )
                FirstRunPoint(
                    stringResource(Res.string.first_run_private_body),
                    stringResource(Res.string.first_run_private),
                    FirstRunConstants.LOCK,
                )
            }

            FirstRunStep.Access -> {
                FirstRunPoint(stringResource(Res.string.first_run_read))
                FirstRunPoint(stringResource(Res.string.first_run_private_body))
                if (canSelect) FirstRunPoint(stringResource(Res.string.first_run_select))
            }

            FirstRunStep.Limited -> {
                FirstRunPoint(stringResource(Res.string.first_run_visible_copies), icon = FirstRunConstants.INFO)
                if (canSelect) {
                    FirstRunPoint(
                        stringResource(Res.string.first_run_add_more),
                        icon = FirstRunConstants.INFO,
                    )
                }
                FirstRunHint(
                    stringResource(Res.string.first_run_change),
                    Modifier.padding(top = PixroostSpacing.space4),
                )
            }

            FirstRunStep.Denied -> FirstRunHint(stringResource(Res.string.first_run_change))

            FirstRunStep.Settings -> {
                val path = when (permissionGroup) {
                    GalleryPermissionGroup.Storage -> Res.string.first_run_storage
                    GalleryPermissionGroup.FilesAndMedia -> Res.string.first_run_files
                    GalleryPermissionGroup.PhotosAndVideos -> Res.string.first_run_photos
                }
                FirstRunHint(stringResource(path))
            }
        }
    }
}
