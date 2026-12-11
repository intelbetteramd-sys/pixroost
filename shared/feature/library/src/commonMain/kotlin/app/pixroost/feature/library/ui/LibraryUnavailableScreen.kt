package app.pixroost.feature.library.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.pixroost.core.result.StorageError
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.ui.component.LibraryEmptyState
import app.pixroost.feature.library.ui.model.LibraryFeedState

/** Startup failures have no feed controller to retry; the app must reopen its storage. */
@Composable
fun LibraryUnavailableScreen(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(PixroostTokens.colors.background), contentAlignment = Alignment.Center) {
        LibraryEmptyState(
            state = LibraryFeedState(loading = false, error = StorageError()),
            onResetFilter = {},
            onRetry = null,
            connectAction = null,
            onConnect = null,
        )
    }
}
