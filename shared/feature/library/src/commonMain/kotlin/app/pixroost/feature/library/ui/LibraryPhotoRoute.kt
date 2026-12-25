package app.pixroost.feature.library.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import app.pixroost.core.result.AppError
import app.pixroost.feature.library.ui.model.LibraryPhotoAccess
import app.pixroost.library.domain.model.LibraryItem

@Composable
fun LibraryPhotoRoute(
    controller: LibraryPhotoController,
    access: LibraryPhotoAccess,
    onWhere: (LibraryItem) -> Unit,
    feed: LibraryFeedController,
    modifier: Modifier = Modifier,
    accessError: AppError? = null,
    needsOriginalPermission: Boolean = false,
    onPermission: (() -> Unit)? = null,
    onCloseDetails: () -> Unit = {},
    detailsOpen: Boolean = false,
    content: @Composable ((LibraryItem) -> Unit, Long?) -> Unit,
) {
    val state by controller.state.collectAsState()
    val current = state.selectedItem
    val closeDetails by rememberUpdatedState(onCloseDetails)
    LaunchedEffect(controller, access, accessError != null) {
        if (accessError == null) controller.updateAccess(access) else controller.pause()
    }
    DisposableEffect(controller) {
        onDispose {
            closeDetails()
            controller.close()
        }
    }
    LibraryPhotoLayout(
        state = state.copy(
            image = state.image.takeIf { state.access == access && accessError == null },
            loading = state.loading || (state.selectedItem != null && state.access != access && accessError == null),
        ),
        onOpen = {
            onCloseDetails()
            controller.open(it, access, enabled = accessError == null)
        },
        onClose = {
            onCloseDetails()
            controller.close()
        },
        navigation = rememberPhotoNavigation(feed, state, access, accessError == null) { item ->
            if (controller.state.value.selectedItem == current && controller.state.value.access == access) {
                onCloseDetails()
                controller.open(item, access)
                feed.photos.reveal(item)
            }
        },
        onWhere = onWhere,
        onRetry = onPermission ?: { controller.retry(access) },
        modifier = modifier,
        accessError = accessError,
        needsOriginalPermission = needsOriginalPermission,
        detailsOpen = detailsOpen,
        content = content,
    )
}
