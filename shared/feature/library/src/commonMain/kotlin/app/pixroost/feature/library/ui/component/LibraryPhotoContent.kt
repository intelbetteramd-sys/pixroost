package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.Image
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import app.pixroost.core.result.AppError
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.photo_title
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
) {
    BoxWithConstraints(modifier) {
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
                LibraryPhotoHeader(state.original?.fileName, onClose, onWhere, detailsOpen)
                LibraryPhotoDate(state.selectedItem?.takenAt)
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val error = accessError ?: state.error
                when {
                    error != null -> LibraryPhotoError(error, needsOriginalPermission, onRetry)

                    state.loading -> CircularProgressIndicator(color = PixroostTokens.colors.primary)

                    state.image != null -> Image(
                        state.image,
                        state.original?.fileName ?: stringResource(Res.string.photo_title),
                        Modifier.fillMaxSize().testTag("library-photo-image"),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
    }
}
