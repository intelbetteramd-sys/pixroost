package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.pixroost.core.result.AppError
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.SecondaryButton
import app.pixroost.designsystem.ui.component.TonalButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_add_folder
import app.pixroost.feature.library.resources.feed_connect_gallery
import app.pixroost.feature.library.resources.feed_contents_count
import app.pixroost.feature.library.resources.feed_refresh
import app.pixroost.feature.library.resources.feed_syncing
import app.pixroost.feature.library.resources.feed_title
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryFilter
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryFeedHeader(
    state: LibraryFeedState,
    onFilter: (LibraryFilter) -> Unit,
    isSynchronizing: Boolean,
    connectionError: AppError?,
    connectAction: LibraryConnectAction?,
    onConnect: (() -> Unit)?,
    onRefresh: (() -> Unit)?,
) {
    val colors = PixroostTokens.colors
    val typography = PixroostTokens.typography
    val spacing = Arrangement.spacedBy(PixroostSpacing.space8)
    Column(Modifier.fillMaxWidth().padding(PixroostSpacing.space8), verticalArrangement = spacing) {
        Text(
            stringResource(Res.string.feed_title),
            modifier = Modifier.semantics { heading() },
            style = typography.title,
            color = colors.text,
        )
        if (state.timeline.isNotEmpty()) {
            Text(
                stringResource(Res.string.feed_contents_count, state.filteredCount),
                style = typography.caption,
                color = colors.textSecondary,
            )
        }
        FeedFilters(state, onFilter)
        if (onRefresh != null || (connectAction != null && onConnect != null)) {
            FlowRow(horizontalArrangement = spacing, verticalArrangement = spacing) {
                if (connectAction != null && onConnect != null) {
                    val label = when (connectAction) {
                        LibraryConnectAction.Gallery -> Res.string.feed_connect_gallery
                        LibraryConnectAction.Folder -> Res.string.feed_add_folder
                    }
                    TonalButton(stringResource(label), onConnect, enabled = !isSynchronizing)
                }
                if (onRefresh != null) {
                    SecondaryButton(stringResource(Res.string.feed_refresh), onRefresh, enabled = !isSynchronizing)
                }
            }
        }
        if (isSynchronizing) {
            Text(stringResource(Res.string.feed_syncing), style = typography.body, color = colors.text)
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.primary, trackColor = colors.line)
        }
        if (connectionError != null) {
            LibraryConnectionError(connectionError)
        }
    }
}
