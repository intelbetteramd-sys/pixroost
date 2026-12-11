package app.pixroost.feature.library.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.feature.library.ui.model.LibraryFeedState
import coil3.ImageLoader

@Composable
internal fun LibraryVisualContent(
    state: LibraryFeedState,
    imageLoader: ImageLoader,
    formFactor: PixroostFormFactor,
    darkTheme: Boolean,
    fontScale: Float,
) {
    val connectAction = when (formFactor) {
        PixroostFormFactor.Mobile -> LibraryConnectAction.Gallery
        PixroostFormFactor.Desktop -> LibraryConnectAction.Folder
    }
    CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
        PixroostTheme(darkTheme = darkTheme, formFactor = formFactor) {
            LibraryScreen(
                state = state,
                onFilter = {},
                onLoadMore = {},
                onJumpMonth = {},
                onRetry = {},
                thumbnail = { item, modifier ->
                    LibraryThumbnail(
                        item = item,
                        imageLoader = imageLoader,
                        modifier = modifier.testTag("${LibraryVisualConstants.TILE_TAG_PREFIX}${item.assetId}"),
                    )
                },
                modifier = Modifier.testTag(LibraryVisualConstants.ROOT_TAG),
                connectAction = connectAction,
                onConnect = {},
                onRefresh = {},
            )
        }
    }
}
