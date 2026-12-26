package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import app.pixroost.core.result.AppError
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.TonalButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_reset_filter
import app.pixroost.feature.library.resources.feed_retry
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.feature.library.ui.model.LibraryFeedState
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryEmptyState(
    state: LibraryFeedState,
    onResetFilter: () -> Unit,
    onRetry: (() -> Unit)?,
    connectAction: LibraryConnectAction?,
    onConnect: (() -> Unit)?,
    modifier: Modifier = Modifier,
    connectionError: AppError? = null,
    onRefresh: (() -> Unit)? = null,
    isSynchronizing: Boolean = false,
) {
    val content = LibraryEmptyContent.resolve(state, connectionError)
    Box(
        modifier.fillMaxWidth().padding(horizontal = PixroostSpacing.space24, vertical = PixroostSpacing.space32),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = LibraryEmptyIconConstants.CONTENT_WIDTH).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LibraryEmptyIcon(content.camera)
            Text(
                stringResource(content.title),
                modifier = Modifier.semantics { heading() },
                style = PixroostTokens.typography.heading,
                color = PixroostTokens.colors.text,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(content.message(canRetry = onRetry != null)),
                style = PixroostTokens.typography.body,
                color = PixroostTokens.colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            if (content.retryRead && onRetry != null) {
                LibraryRecoveryActions(
                    onRetry = onRetry,
                    onRefresh = onRefresh,
                    connectAction = connectAction.takeIf { content.action == LibraryEmptyContent.Action.Connect },
                    onConnect = onConnect,
                    isSynchronizing = isSynchronizing,
                )
                return@Column
            }
            when (content.action) {
                LibraryEmptyContent.Action.Retry -> if (onRetry != null) {
                    TonalButton(stringResource(Res.string.feed_retry), onRetry)
                }

                LibraryEmptyContent.Action.Refresh -> (onRefresh ?: onRetry)?.let { refresh ->
                    TonalButton(stringResource(Res.string.feed_retry), refresh, enabled = !isSynchronizing)
                }

                LibraryEmptyContent.Action.Reset -> TonalButton(
                    stringResource(Res.string.feed_reset_filter),
                    onResetFilter,
                )

                LibraryEmptyContent.Action.Connect -> if (connectAction != null && onConnect != null) {
                    TonalButton(LibraryConnectLabel.text(connectAction), onConnect, enabled = !isSynchronizing)
                }
            }
        }
    }
}
