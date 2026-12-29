package app.pixroost.android.library

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.app.ui.firstrun.FirstRunScreen
import app.pixroost.app.ui.firstrun.FirstRunStep
import app.pixroost.app.ui.firstrun.GalleryPermissionGroup
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun AndroidFirstRun(flow: GalleryFirstRun, step: FirstRunStep, request: () -> Unit, settings: () -> Unit) {
    BackHandler(enabled = step != FirstRunStep.Welcome, onBack = flow::back)
    PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
        FirstRunScreen(
            step = step,
            canSelect = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            permissionGroup = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> GalleryPermissionGroup.PhotosAndVideos
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> GalleryPermissionGroup.FilesAndMedia
                else -> GalleryPermissionGroup.Storage
            },
            onPrimary = { flow.primary(request, settings) },
            onSecondary = { flow.secondary(settings) },
            modifier = Modifier.fillMaxSize().background(PixroostTokens.colors.background).safeDrawingPadding(),
            partial = flow.partial,
            error = flow.error,
            busy = flow.busy,
        )
    }
}
