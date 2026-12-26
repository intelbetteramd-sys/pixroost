package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.ui.component.SecondaryButton
import app.pixroost.designsystem.ui.component.TonalButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_refresh_source
import app.pixroost.feature.library.resources.feed_reload
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import org.jetbrains.compose.resources.stringResource

/** Reading the local index is independent of permission prompts and source synchronization. */
@Composable
internal fun LibraryRecoveryActions(
    onRetry: () -> Unit,
    onRefresh: (() -> Unit)?,
    connectAction: LibraryConnectAction?,
    onConnect: (() -> Unit)?,
    isSynchronizing: Boolean,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
    ) {
        TonalButton(
            stringResource(Res.string.feed_reload),
            onRetry,
            Modifier.testTag("library-retry-read"),
        )
        val recover = if (connectAction != null) onConnect else onRefresh
        if (recover != null) {
            SecondaryButton(
                if (connectAction != null) {
                    LibraryConnectLabel.text(connectAction)
                } else {
                    stringResource(Res.string.feed_refresh_source)
                },
                recover,
                Modifier.testTag("library-retry-source"),
                enabled = !isSynchronizing,
            )
        }
    }
}
