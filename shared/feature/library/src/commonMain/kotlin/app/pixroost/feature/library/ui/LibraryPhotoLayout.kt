package app.pixroost.feature.library.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.DpSize
import app.pixroost.core.result.AppError
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.ui.component.LibraryPhotoContent
import app.pixroost.feature.library.ui.component.rememberLibraryPhotoFeedSize
import app.pixroost.feature.library.ui.model.LibraryPhotoNavigation
import app.pixroost.feature.library.ui.model.LibraryPhotoState
import app.pixroost.library.domain.model.LibraryItem

/** Keeps the real feed alive underneath the selected photo, preserving its viewport and focus targets. */
@Composable
internal fun LibraryPhotoLayout(
    state: LibraryPhotoState,
    onOpen: (LibraryItem) -> Unit,
    onClose: () -> Unit,
    onWhere: (LibraryItem) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    accessError: AppError? = null,
    needsOriginalPermission: Boolean = false,
    detailsOpen: Boolean = false,
    navigation: LibraryPhotoNavigation = LibraryPhotoNavigation(),
    content: @Composable ((LibraryItem) -> Unit, Long?) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val feedSize = rememberLibraryPhotoFeedSize(state.selectedItem != null, DpSize(maxWidth, maxHeight))
        val hiddenFeed = if (state.selectedItem != null) Modifier.clearAndSetSemantics { } else Modifier
        Box(
            hiddenFeed.requiredSize(feedSize.width, feedSize.height).focusProperties {
                onEnter = { if (state.selectedItem != null) cancelFocusChange() }
            }.focusGroup(),
        ) { content(onOpen, state.selectedItem?.assetId) }
        state.selectedItem?.let { item ->
            Surface(Modifier.fillMaxSize(), color = PixroostTokens.colors.background) {
                LibraryPhotoContent(
                    state,
                    onClose,
                    { onWhere(item) },
                    onRetry,
                    Modifier.fillMaxSize().onPreviewKeyEvent {
                        if (it.key == Key.Escape && it.type == KeyEventType.KeyUp) {
                            onClose()
                            true
                        } else {
                            false
                        }
                    },
                    accessError,
                    needsOriginalPermission,
                    detailsOpen,
                    navigation,
                )
            }
        }
    }
}
