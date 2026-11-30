package app.pixroost.designsystem.ui.component

import androidx.compose.runtime.Composable
import app.pixroost.designsystem.resources.Res
import app.pixroost.designsystem.resources.library_filter_all
import app.pixroost.designsystem.resources.library_filter_cloud_only
import app.pixroost.designsystem.resources.library_filter_not_on_computer
import app.pixroost.designsystem.resources.library_filter_videos
import app.pixroost.designsystem.ui.model.LibraryFilter
import app.pixroost.designsystem.ui.model.LibrarySourceOption
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryFilterItems(
    selected: LibraryFilter,
    onSelect: (LibraryFilter) -> Unit,
    sources: List<LibrarySourceOption>,
    totalCount: Int,
    enabled: Boolean,
    videosEnabled: Boolean,
) {
    LibraryFilterChip(
        stringResource(Res.string.library_filter_all),
        selected == LibraryFilter.All,
        { onSelect(LibraryFilter.All) },
        enabled,
    )
    LibrarySourceMenu(selected, onSelect, sources, totalCount, enabled)
    LibraryFilterChip(
        stringResource(Res.string.library_filter_not_on_computer),
        selected == LibraryFilter.NotOnComputer,
        { onSelect(LibraryFilter.NotOnComputer) },
        enabled,
    )
    LibraryFilterChip(
        stringResource(Res.string.library_filter_cloud_only),
        selected == LibraryFilter.CloudOnly,
        { onSelect(LibraryFilter.CloudOnly) },
        enabled,
    )
    LibraryFilterChip(
        stringResource(Res.string.library_filter_videos),
        selected == LibraryFilter.Videos,
        { onSelect(LibraryFilter.Videos) },
        enabled && videosEnabled,
    )
}
