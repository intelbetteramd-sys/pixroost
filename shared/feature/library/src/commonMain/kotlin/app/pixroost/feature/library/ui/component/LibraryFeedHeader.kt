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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import app.pixroost.core.result.AppError
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.TonalButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_newer
import app.pixroost.feature.library.resources.feed_syncing
import app.pixroost.feature.library.resources.feed_to_latest
import app.pixroost.feature.library.ui.LibraryFeedTitle
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryFilter
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryFeedHeader(
    state: LibraryFeedState,
    onFilter: (LibraryFilter) -> Unit,
    isSynchronizing: Boolean,
    isLimitedAccess: Boolean,
    connectionError: AppError?,
    connectAction: LibraryConnectAction?,
    onConnect: (() -> Unit)?,
    onRefresh: (() -> Unit)?,
    modifier: Modifier = Modifier,
    horizontalInset: Dp = PixroostSpacing.space16,
    sourceWarning: String? = null,
    onLoadNewer: (() -> Unit)? = null,
) {
    val colors = PixroostTokens.colors
    val typography = PixroostTokens.typography
    val spacing = Arrangement.spacedBy(PixroostSpacing.space8)
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    Column(
        modifier.fillMaxWidth().padding(horizontal = horizontalInset, vertical = PixroostSpacing.space4),
        verticalArrangement = spacing,
    ) {
        if (desktop) {
            LibraryFeedTitle(state)
            LibraryDesktopCommands(isSynchronizing, connectAction, onConnect, onRefresh)
        }
        FeedFilters(state, onFilter)
        if (state.canReturnToLatest) {
            FlowRow(horizontalArrangement = spacing, verticalArrangement = spacing) {
                TonalButton(
                    stringResource(Res.string.feed_to_latest),
                    { onFilter(state.filter) },
                    Modifier.testTag("library-to-latest"),
                )
                if (onLoadNewer != null) {
                    TonalButton(
                        stringResource(Res.string.feed_newer),
                        onLoadNewer,
                        Modifier.testTag("library-newer"),
                        enabled = !state.loading && state.error == null,
                    )
                }
            }
        }
        if (sourceWarning != null) {
            Text(
                sourceWarning,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = typography.body,
                color = colors.text,
            )
        }
        if (isLimitedAccess) LibraryLimitedAccess(onConnect)
        if (isSynchronizing) {
            Text(stringResource(Res.string.feed_syncing), style = typography.body, color = colors.text)
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.primary, trackColor = colors.line)
        }
        if (connectionError != null && state.groups.isNotEmpty()) LibraryConnectionError(connectionError)
    }
}
