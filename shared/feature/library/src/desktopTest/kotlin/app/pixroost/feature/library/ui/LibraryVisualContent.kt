package app.pixroost.feature.library.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.ui.PixroostApp
import app.pixroost.core.result.AppError
import app.pixroost.designsystem.theme.PixroostFormFactor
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
    limitedAccess: Boolean = false,
    isSynchronizing: Boolean = false,
    connectionError: AppError? = null,
    deniedAccess: Boolean = false,
    startupFailure: Boolean = false,
) {
    val connectAction = if (deniedAccess) {
        LibraryConnectAction.Settings
    } else {
        when (formFactor) {
            PixroostFormFactor.Mobile -> LibraryConnectAction.Gallery
            PixroostFormFactor.Desktop -> LibraryConnectAction.Folder
        }
    }
    CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
        val platform = if (formFactor == PixroostFormFactor.Mobile) AppPlatform.Mobile else AppPlatform.Desktop
        PixroostApp(
            sections = AppSections.forPlatform(platform),
            platform = platform,
            modifier = Modifier.testTag(LibraryVisualConstants.ROOT_TAG),
            darkTheme = darkTheme,
            appBarActions = {
                if (!startupFailure) LibraryFeedActions(isSynchronizing, connectAction, {}, {})
            },
        ) { destination ->
            check(destination == AppDestination.Feed) { "Capture fixtures show only the real feed destination" }
            if (startupFailure) {
                LibraryUnavailableScreen()
                return@PixroostApp
            }
            LibraryScreen(
                state = state,
                onFilter = {},
                onLoadMore = {},
                onLoadNewer = {},
                onJumpMonth = {},
                onRetry = {},
                thumbnail = { item, modifier ->
                    LibraryThumbnail(
                        item = item,
                        imageLoader = imageLoader,
                        modifier = modifier.testTag("${LibraryVisualConstants.TILE_TAG_PREFIX}${item.assetId}"),
                    )
                },
                connectAction = connectAction,
                isLimitedAccess = limitedAccess,
                isSynchronizing = isSynchronizing,
                connectionError = connectionError,
                onConnect = {},
                onRefresh = {},
            )
        }
    }
}
