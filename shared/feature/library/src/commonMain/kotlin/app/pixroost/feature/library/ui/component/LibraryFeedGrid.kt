package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryItem
import kotlinx.datetime.LocalDate

@Composable
internal fun LibraryFeedGrid(
    state: LibraryFeedState,
    presentation: LibraryGridPresentation,
    onJumpMonth: (LocalDate?) -> Unit,
    grid: LazyGridState,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpen: ((LibraryItem) -> Unit)?,
    selectedAssetId: Long?,
    focus: LibraryFeedFocus,
    thumbnail: @Composable (LibraryItem, Modifier) -> Unit,
    contentPadding: PaddingValues,
    viewportHeight: Dp,
    emptyContent: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
) {
    val spacing = if (PixroostTokens.formFactor == PixroostFormFactor.Desktop) {
        LibraryGridConstants.DESKTOP_TILE_GAP
    } else {
        LibraryGridConstants.TILE_GAP
    }
    val gap = Arrangement.spacedBy(spacing)
    val thumbnailShape = libraryThumbnailShape()
    var headerHeight by remember { mutableIntStateOf(0) }
    val emptyHeight = (viewportHeight - with(LocalDensity.current) { headerHeight.toDp() }).coerceAtLeast(0.dp)
    val loadMore by rememberUpdatedState(onLoadMore)
    LibraryFeedViewport(state, grid, onRetry, onJumpMonth, viewportHeight, modifier) {
        LazyVerticalGrid(
            columns = presentation.columns,
            modifier = Modifier.fillMaxSize()
                .libraryDensityGesture(presentation.phone, presentation::zoom)
                .libraryDensitySemantics(presentation)
                .focusRequester(focus.gridRequester).focusable()
                .testTag("library-grid"),
            state = grid,
            contentPadding = contentPadding,
            horizontalArrangement = gap,
            verticalArrangement = gap,
        ) {
            item(key = LibraryGridConstants.HEADER_KEY, span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.onSizeChanged { headerHeight = it.height }) { header() }
            }
            if (state.loading && state.groups.isEmpty()) {
                items(LibraryGridConstants.PLACEHOLDERS, contentType = { "placeholder" }) {
                    Spacer(
                        Modifier.aspectRatio(1f)
                            .clip(thumbnailShape)
                            .background(PixroostTokens.colors.line),
                    )
                }
            }
            val dateInset = if (contentPadding.calculateLeftPadding(LayoutDirection.Ltr) > 0.dp) {
                0.dp
            } else {
                PixroostSpacing.space16
            }
            libraryMediaGroups(state.groups, state.today, dateInset, onOpen, thumbnail, selectedAssetId, focus)
            item(key = LibraryGridConstants.STATUS_KEY, span = { GridItemSpan(maxLineSpan) }) {
                if (state.groups.isEmpty() && !state.loading) {
                    emptyContent(Modifier.heightIn(min = emptyHeight))
                } else if (state.loading) {
                    LibraryFeedStatus(state, onRetry)
                }
                if (state.hasMore && !state.loading && state.error == null) {
                    LaunchedEffect(state.groups.lastOrNull()?.items?.lastOrNull()?.assetId) { loadMore() }
                }
            }
        }
    }
}
