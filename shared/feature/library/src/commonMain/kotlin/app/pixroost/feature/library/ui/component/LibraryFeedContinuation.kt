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
import app.pixroost.feature.library.ui.LibraryFeedWindow
import app.pixroost.feature.library.ui.model.LibraryFeedState
import org.jetbrains.compose.resources.stringResource

/** Large viewports may show the footer and the first page at once. Never evict that page automatically. */
@Composable
internal fun LibraryFeedContinuation(state: LibraryFeedState, onLoadMore: () -> Unit) {
    val loadMore by rememberUpdatedState(onLoadMore)
    val size = state.groups.sumOf { it.items.size }
    val evicted = size + LibraryFeedWindow.PAGE_SIZE - LibraryFeedWindow.MAX_ITEMS
    val anchor = state.anchor?.cursor
    val firstPageVisible = anchor == null || state.groups.asSequence().flatMap { it.items.asSequence() }
        .take(evicted.coerceAtLeast(0)).any { it.assetId == anchor.assetId }
    if (evicted > 0 && firstPageVisible) {
        TonalButton(stringResource(Res.string.feed_older), onLoadMore, Modifier.testTag("library-older"))
    } else {
        LaunchedEffect(state.groups.lastOrNull()?.items?.lastOrNull()?.assetId) { loadMore() }
    }
}
