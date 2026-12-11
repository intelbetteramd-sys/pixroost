package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.ui.component.SecondaryButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_refresh
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryDesktopCommands(
    isSynchronizing: Boolean,
    connectAction: LibraryConnectAction?,
    onConnect: (() -> Unit)?,
    onRefresh: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (onConnect != null || onRefresh != null) {
        FlowRow(
            modifier,
            horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
            verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space4),
        ) {
            if (connectAction != null && onConnect != null) {
                SecondaryButton(LibraryConnectLabel.text(connectAction), onConnect, enabled = !isSynchronizing)
            }
            if (onRefresh != null) {
                SecondaryButton(stringResource(Res.string.feed_refresh), onRefresh, enabled = !isSynchronizing)
            }
        }
    }
}
