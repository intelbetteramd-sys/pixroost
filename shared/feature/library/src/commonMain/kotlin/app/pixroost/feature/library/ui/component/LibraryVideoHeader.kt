package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.LabeledIconButton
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
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space12),
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
    ) {
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space12),
        ) {
            LabeledIconButton(
                stringResource(Res.string.video_close),
                onClose,
                Modifier.focusRequester(close).testTag("library-video-close"),
            ) { LibraryCloseIcon() }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8)) {
                Text(
                    state.fileName ?: stringResource(Res.string.feed_video),
                    style = PixroostTokens.typography.heading,
                    color = PixroostTokens.colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                LibraryPhotoDate(state.selectedItem?.takenAt)
            }
        }
        TonalButton(
            stringResource(Res.string.where_title),
            onWhere,
            Modifier.focusRequester(where).testTag("library-video-where"),
        )
    }
}
