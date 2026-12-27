package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.pixroost.designsystem.ui.component.TonalButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_older
import app.pixroost.feature.library.ui.LibraryFeedPaging
import app.pixroost.feature.library.ui.model.LibraryFeedState
import org.jetbrains.compose.resources.stringResource

/** Large viewports may show the footer and the first page at once. Never evict that page automatically. */
@Composable
internal fun LibraryFeedContinuation(state: LibraryFeedState, onLoadMore: (Boolean) -> Unit) {
    val loadMore by rememberUpdatedState(onLoadMore)
    if (LibraryFeedPaging.canAutoAppend(state)) {
        LaunchedEffect(state.groups.lastOrNull()?.items?.lastOrNull()?.assetId) { loadMore(true) }
    } else {
        TonalButton(
            stringResource(Res.string.feed_older),
            { onLoadMore(false) },
            Modifier.testTag("library-older"),
        )
    }
}
