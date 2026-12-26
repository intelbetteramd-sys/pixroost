package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.SecondaryButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_loading
import app.pixroost.feature.library.resources.feed_read_error
import app.pixroost.feature.library.resources.feed_retry
import app.pixroost.feature.library.ui.model.LibraryFeedState
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryFeedStatus(state: LibraryFeedState, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val label = if (state.error == null) Res.string.feed_loading else Res.string.feed_read_error
    FlowRow(
        modifier.fillMaxWidth()
            .then(if (state.error == null) Modifier else Modifier.verticalScroll(rememberScrollState()))
            .padding(horizontal = PixroostSpacing.space16, vertical = PixroostSpacing.space8)
            .semantics { liveRegion = LiveRegionMode.Polite },
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space12),
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
    ) {
        Text(
            stringResource(label),
            style = PixroostTokens.typography.body,
            color = PixroostTokens.colors.textSecondary,
        )
        if (state.error != null) {
            SecondaryButton(
                stringResource(Res.string.feed_retry),
                onRetry,
                Modifier.testTag("library-retry-read"),
            )
        }
    }
}
