package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_contents_count
import app.pixroost.feature.library.resources.feed_title
import app.pixroost.feature.library.ui.model.LibraryFeedState
import org.jetbrains.compose.resources.stringResource

/** The desktop feed title and real filtered count. Mobile titles belong to the app bar. */
@Composable
internal fun LibraryFeedTitle(state: LibraryFeedState, modifier: Modifier = Modifier) {
    val colors = PixroostTokens.colors
    val typography = PixroostTokens.typography
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space12),
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space4),
    ) {
        Text(
            stringResource(Res.string.feed_title),
            modifier = Modifier.alignByBaseline().semantics { heading() },
            style = typography.title,
            color = colors.text,
        )
        if (state.timeline.isNotEmpty()) {
            Text(
                stringResource(Res.string.feed_contents_count, state.filteredCount),
                modifier = Modifier.alignByBaseline(),
                style = typography.caption,
                color = colors.textSecondary,
            )
        }
    }
}
