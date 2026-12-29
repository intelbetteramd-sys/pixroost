package app.pixroost.feature.library.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import app.pixroost.core.result.AppError
import app.pixroost.library.domain.model.LibraryItem

@Composable
fun LibraryDetailsRoute(
    controller: LibraryDetailsController,
    preview: @Composable (LibraryItem, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    accessError: AppError? = null,
    videoPlaybackUnavailable: Boolean = false,
    content: @Composable ((LibraryItem) -> Unit, Long?) -> Unit,
) {
    val state by controller.state.collectAsState()
    LibraryDetailsLayout(
        state,
        controller::open,
        controller::close,
        controller::retry,
        preview,
        modifier,
        accessError,
        videoPlaybackUnavailable,
        content,
    )
}
