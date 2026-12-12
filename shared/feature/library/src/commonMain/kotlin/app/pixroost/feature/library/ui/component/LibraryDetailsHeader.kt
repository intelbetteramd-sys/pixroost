package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.LabeledIconButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.where_close
import app.pixroost.feature.library.resources.where_title
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryDetailsHeader(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        closeFocus.requestFocus()
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = PixroostSpacing.space48),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.where_title),
            Modifier.weight(1f).semantics { heading() },
            style = PixroostTokens.typography.heading,
            color = PixroostTokens.colors.text,
        )
        LabeledIconButton(stringResource(Res.string.where_close), onClose, Modifier.focusRequester(closeFocus)) {
            LibraryCloseIcon()
        }
    }
}
