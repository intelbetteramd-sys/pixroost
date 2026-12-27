package app.pixroost.feature.library.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.DpSize
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.ui.component.LibraryVideoContent
import app.pixroost.feature.library.ui.component.rememberLibraryPhotoFeedSize
import app.pixroost.feature.library.ui.model.LibraryVideoState

/** Pass the selected asset ID to LibraryScreen so it can restore tile focus on close. */
@Composable
fun LibraryVideoLayout(
    state: LibraryVideoState,
    onClose: () -> Unit,
    onWhere: () -> Unit,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    video: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    detailsOpen: Boolean = false,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val item = state.selectedItem
        val feedSize = rememberLibraryPhotoFeedSize(item != null, DpSize(maxWidth, maxHeight))
        val feed = if (item != null) Modifier.clearAndSetSemantics { } else Modifier
        Box(
            feed.requiredSize(feedSize.width, feedSize.height).focusProperties {
                onEnter = { if (item != null) cancelFocusChange() }
            }.focusGroup(),
        ) { content() }
        if (item != null) {
            key(item.assetId) {
                Surface(
                    Modifier.fillMaxSize().onPreviewKeyEvent {
                        if (!detailsOpen && it.key == Key.Escape && it.type == KeyEventType.KeyUp) {
                            onClose()
                            true
                        } else {
                            false
                        }
                    },
                    color = PixroostTokens.colors.background,
                ) {
                    LibraryVideoContent(state, onClose, onWhere, onToggle, onSeek, onRetry, video, detailsOpen)
                }
            }
        }
    }
}
