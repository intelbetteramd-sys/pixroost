package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import app.pixroost.core.result.AppError
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.TonalButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.photo_retry_navigation
import app.pixroost.feature.library.resources.photo_title
import app.pixroost.feature.library.ui.model.LibraryPhotoNavigation
import app.pixroost.feature.library.ui.model.LibraryPhotoState
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryPhotoContent(
    state: LibraryPhotoState,
    onClose: () -> Unit,
    onWhere: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    accessError: AppError? = null,
    needsOriginalPermission: Boolean = false,
    detailsOpen: Boolean = false,
    navigation: LibraryPhotoNavigation = LibraryPhotoNavigation(),
) {
    val image = state.image?.takeIf { accessError == null && state.error == null && !state.loading }
    val zoom = remember(image, state.selectedItem?.assetId) {
        image?.let { LibraryPhotoZoom(IntSize(it.width, it.height)) }
    }
    val focus = remember { LibraryPhotoFocus() }
    val keys = if (detailsOpen || accessError != null) modifier else modifier.libraryPhotoKeys(zoom, navigation)
    BoxWithConstraints(keys.then(focus.group(navigation, detailsOpen))) {
        Column(
            Modifier.fillMaxSize().padding(PixroostSpacing.space16).testTag("library-photo"),
            verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space12),
        ) {
            Column(
                Modifier.fillMaxWidth().heightIn(
                    max = this@BoxWithConstraints.maxHeight / LibraryPhotoConstants.HEADER_HEIGHT_DIVISOR,
                )
                    .verticalScroll(rememberScrollState()).padding(PixroostSpacing.space8),
                verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
            ) {
                LibraryPhotoHeader(state.original?.fileName, onClose, onWhere, detailsOpen, focus.close)
                LibraryPhotoDate(state.selectedItem?.takenAt)
                navigation.retry?.let { retry ->
                    TonalButton(
                        stringResource(Res.string.photo_retry_navigation),
                        retry,
                        Modifier.testTag("photo-retry-navigation"),
                    )
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val error = accessError ?: state.error
                when {
                    error != null -> LibraryPhotoError(error, needsOriginalPermission, onRetry)

                    state.loading -> CircularProgressIndicator(color = PixroostTokens.colors.primary)

                    image != null && zoom != null -> LibraryZoomImage(
                        image,
                        state.original?.fileName ?: stringResource(Res.string.photo_title),
                        zoom,
                        navigation,
                    )
                }
            }
            if (accessError == null) LibraryPhotoToolbar(zoom, navigation, focus)
        }
    }
}
