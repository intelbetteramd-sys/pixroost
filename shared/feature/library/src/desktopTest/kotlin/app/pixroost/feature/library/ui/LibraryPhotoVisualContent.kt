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
import app.pixroost.feature.library.ui.model.LibraryDetailsState
import app.pixroost.feature.library.ui.model.LibraryPhotoState
import coil3.ImageLoader

@Composable
internal fun LibraryPhotoVisualContent(
    case: LibraryVisualCase,
    photo: LibraryPhotoState,
    loader: ImageLoader,
    showWhere: Boolean,
    permission: Boolean,
) {
    val platform = if (case.formFactor == PixroostFormFactor.Desktop) AppPlatform.Desktop else AppPlatform.Mobile
    val details = if (showWhere) LibraryDetailsVisualFixtures.state else LibraryDetailsState()
    CompositionLocalProvider(LocalDensity provides Density(1f, case.fontScale)) {
        PixroostApp(
            AppSections.forPlatform(platform),
            platform,
            Modifier.testTag(LibraryVisualConstants.ROOT_TAG),
            darkTheme = case.dark,
            immersiveFeed = true,
        ) {
            LibraryDetailsLayout(details, {
            }, {}, {}, { item, modifier -> LibraryCopyPreview(item, loader, modifier) }) { _, _ ->
                LibraryPhotoLayout(photo, {
                }, {}, {}, {}, detailsOpen = showWhere, needsOriginalPermission = permission) { _, selected ->
                    LibraryScreen(
                        LibraryDetailsVisualFixtures.feed,
                        {},
                        {},
                        {},
                        {},
                        thumbnail = { item, modifier -> LibraryThumbnail(item, loader, modifier) },
                        selectedAssetId = selected,
                    )
                }
            }
        }
    }
}
