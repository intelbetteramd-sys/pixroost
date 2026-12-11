package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.SecondaryButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_empty
import app.pixroost.feature.library.resources.feed_empty_filter
import app.pixroost.feature.library.resources.feed_loading
import app.pixroost.feature.library.resources.feed_read_error
import app.pixroost.feature.library.resources.feed_retry
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryFilter
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryFeedStatus(state: LibraryFeedState, onRetry: () -> Unit) {
    val label = when {
        state.error != null -> Res.string.feed_read_error
        state.loading -> Res.string.feed_loading
        state.groups.isEmpty() && state.filter == LibraryFilter.All -> Res.string.feed_empty
        state.groups.isEmpty() -> Res.string.feed_empty_filter
        else -> null
    }
    if (label != null) {
        Column(
            Modifier.fillMaxWidth()
                .padding(PixroostSpacing.space16)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
        ) {
            Text(
                stringResource(label),
                style = PixroostTokens.typography.body,
                color = PixroostTokens.colors.textSecondary,
            )
            if (state.error != null) SecondaryButton(stringResource(Res.string.feed_retry), onRetry)
        }
    }
}
