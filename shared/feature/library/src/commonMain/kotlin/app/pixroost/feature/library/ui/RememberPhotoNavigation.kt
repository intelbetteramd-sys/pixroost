package app.pixroost.feature.library.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.errorOrNull
import app.pixroost.feature.library.ui.model.LibraryPhotoAccess
import app.pixroost.feature.library.ui.model.LibraryPhotoNavigation
import app.pixroost.feature.library.ui.model.LibraryPhotoState
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.library.domain.model.LibraryPhotoNeighbours

@Composable
internal fun rememberPhotoNavigation(
    feed: LibraryFeedController,
    state: LibraryPhotoState,
    access: LibraryPhotoAccess,
    enabled: Boolean,
    onMove: (LibraryItem) -> Unit,
): LibraryPhotoNavigation {
    val item = state.selectedItem
    if (item == null || !enabled || state.access != access) return LibraryPhotoNavigation()
    val feedState by feed.state.collectAsState()
    val filter = feedState.filter
    var neighbours by remember(feed, item, filter, access) { mutableStateOf<LibraryPhotoNeighbours?>(null) }
    var attempt by remember(feed, item, filter, access) { mutableIntStateOf(0) }
    var failed by remember(feed, item, filter, access) { mutableStateOf(false) }
    LaunchedEffect(feed, item, filter, access, attempt) {
        appCatching {
            feed.photos.neighbours(item, filter).collect { neighbours = it }
        }.errorOrNull()?.let {
            neighbours = null
            failed = true
        }
    }
    return LibraryPhotoNavigation(
        neighbours?.previous?.let { { onMove(it) } },
        neighbours?.next?.let { { onMove(it) } },
        pending = !failed && neighbours == null,
        retry = if (failed) {
            {
                failed = false
                attempt++
            }
        } else {
            null
        },
    )
}
