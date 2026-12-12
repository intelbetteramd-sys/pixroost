package app.pixroost.feature.library.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.ui.PixroostApp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.feature.library.ui.model.LibraryDetailsState
import coil3.ImageLoader

@Composable
internal fun LibraryDetailsVisualContent(case: LibraryVisualCase, details: LibraryDetailsState, loader: ImageLoader) {
    val platform = if (case.formFactor == PixroostFormFactor.Desktop) AppPlatform.Desktop else AppPlatform.Mobile
    val connect = if (platform == AppPlatform.Desktop) LibraryConnectAction.Folder else LibraryConnectAction.Gallery
    CompositionLocalProvider(LocalDensity provides Density(1f, case.fontScale)) {
        PixroostApp(
            AppSections.forPlatform(platform),
            platform,
            Modifier.testTag(LibraryVisualConstants.ROOT_TAG),
            darkTheme = case.dark,
            appBarActions = { LibraryFeedActions(false, connect, {}, {}) },
        ) {
            LibraryDetailsLayout(details, {
            }, {}, {}, { item, modifier -> LibraryCopyPreview(item, loader, modifier) }) { open, selected ->
                LibraryScreen(
                    LibraryDetailsVisualFixtures.feed,
                    {},
                    {},
                    {},
                    {},
                    thumbnail = { item, modifier -> LibraryThumbnail(item, loader, modifier) },
                    onOpen = open,
                    selectedAssetId = selected,
                    connectAction = connect,
                    onConnect = {},
                    onRefresh = {},
                )
            }
        }
    }
}
