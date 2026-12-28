package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.ui.component.TonalButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.photo_close
import app.pixroost.feature.library.resources.photo_title
import app.pixroost.feature.library.resources.where_title
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryPhotoHeader(
    fileName: String?,
    onClose: () -> Unit,
    onWhere: () -> Unit,
    detailsOpen: Boolean,
    focus: FocusRequester,
) {
    val whereFocus = remember { FocusRequester() }
    var previousDetails by remember { mutableStateOf(detailsOpen) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        focus.requestFocus()
    }
    LaunchedEffect(detailsOpen) {
        if (previousDetails && !detailsOpen) {
            withFrameNanos { }
            whereFocus.requestFocus()
        }
        previousDetails = detailsOpen
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space12),
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
    ) {
        LibraryViewerTitle(
            title = fileName ?: stringResource(Res.string.photo_title),
            closeLabel = stringResource(Res.string.photo_close),
            onClose = onClose,
            modifier = Modifier.weight(1f),
            closeModifier = Modifier.focusRequester(focus).testTag("library-photo-close"),
        )
        TonalButton(
            stringResource(Res.string.where_title),
            onWhere,
            Modifier.focusRequester(whereFocus).testTag("library-photo-where"),
        )
    }
}
