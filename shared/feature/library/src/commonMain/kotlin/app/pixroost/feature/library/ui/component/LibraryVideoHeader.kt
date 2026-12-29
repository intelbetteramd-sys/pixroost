package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.TonalButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_video
import app.pixroost.feature.library.resources.video_close
import app.pixroost.feature.library.resources.where_title
import app.pixroost.feature.library.ui.model.LibraryVideoState
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryVideoHeader(
    state: LibraryVideoState,
    onClose: () -> Unit,
    onWhere: () -> Unit,
    close: FocusRequester,
    where: FocusRequester,
) {
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    FlowRow(
        if (desktop) Modifier.fillMaxWidth().padding(PixroostSpacing.space8) else Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space12),
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
    ) {
        LibraryViewerTitle(
            title = state.fileName ?: stringResource(Res.string.feed_video),
            closeLabel = stringResource(Res.string.video_close),
            onClose = onClose,
            modifier = Modifier.weight(1f),
            closeModifier = Modifier.focusRequester(close).testTag("library-video-close"),
            maxLines = 2,
            takenAt = state.selectedItem?.takenAt,
        )
        TonalButton(
            stringResource(Res.string.where_title),
            onWhere,
            Modifier.focusRequester(where).testTag("library-video-where"),
        )
    }
}
