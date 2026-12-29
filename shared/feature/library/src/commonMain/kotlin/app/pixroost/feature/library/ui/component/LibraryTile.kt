package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_asset_description
import app.pixroost.feature.library.resources.feed_live_photo
import app.pixroost.feature.library.resources.feed_photo
import app.pixroost.feature.library.resources.feed_source_unknown
import app.pixroost.feature.library.resources.feed_video
import app.pixroost.feature.library.resources.where_selected
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.sources.api.domain.model.MediaType
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryTile(
    item: LibraryItem,
    date: LocalDate?,
    onOpen: ((LibraryItem) -> Unit)?,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    focus: LibraryFeedFocus? = null,
    thumbnail: @Composable (LibraryItem, Modifier) -> Unit,
) {
    val type = when (item.type) {
        MediaType.PHOTO -> Res.string.feed_photo
        MediaType.VIDEO -> Res.string.feed_video
        MediaType.LIVE_PHOTO -> Res.string.feed_live_photo
    }
    val locations = remember(item.locations) { LibraryPlaceOrder.sorted(item.locations) }
    val names = locations.map { it.title }.filter { it.isNotBlank() }.distinct()
    val sources = if (names.isEmpty()) stringResource(Res.string.feed_source_unknown) else names.joinToString()
    val description = stringResource(
        Res.string.feed_asset_description,
        stringResource(type),
        LibraryDateText.day(date),
        sources,
    )
    val shape = libraryThumbnailShape()
    val selectedLabel = if (selected) stringResource(Res.string.where_selected) else ""
    val focusModifier = if (onOpen == null) {
        Modifier
    } else {
        focus?.rememberTileRequester(item.assetId)?.let { Modifier.focusRequester(it) } ?: Modifier
    }
    Box(
        modifier = modifier.aspectRatio(1f)
            .clip(shape)
            .background(PixroostTokens.colors.line)
            .then(focusModifier)
            .tileActions(item, selected, onOpen)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                this.selected = selected
                if (selected) stateDescription = selectedLabel
            }.testTag("library-tile-${item.assetId}"),
    ) {
        thumbnail(item, Modifier.matchParentSize())
        if (locations.isNotEmpty()) {
            LibraryTilePlaces(
                locations,
                Modifier.align(Alignment.BottomStart).padding(PixroostSpacing.space4),
            )
        }
        if (item.type == MediaType.VIDEO) {
            LibraryVideoBadge(item.durationMillis, Modifier.align(Alignment.TopEnd).padding(PixroostSpacing.space4))
        }
    }
}

@Composable
private fun Modifier.tileActions(item: LibraryItem, selected: Boolean, onOpen: ((LibraryItem) -> Unit)?): Modifier {
    val open = if (onOpen == null) Modifier else Modifier.clickable(role = Role.Button) { onOpen(item) }
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    val focused = if (desktop) remember(item.assetId) { mutableStateOf(false) } else null
    val target = if (focused == null) this else onFocusChanged { focused.value = it.isFocused }
    val color = when {
        focused?.value == true -> PixroostTokens.colors.focus
        selected -> PixroostTokens.colors.primary
        else -> return target.then(open)
    }
    return target.then(open).border(LibraryDetailsConstants.SELECTED_BORDER, color, libraryThumbnailShape())
}
