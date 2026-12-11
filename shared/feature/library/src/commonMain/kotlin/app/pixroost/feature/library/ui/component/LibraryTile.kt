package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_asset_description
import app.pixroost.feature.library.resources.feed_live_photo
import app.pixroost.feature.library.resources.feed_photo
import app.pixroost.feature.library.resources.feed_source_unknown
import app.pixroost.feature.library.resources.feed_video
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
    thumbnail: @Composable (LibraryItem, Modifier) -> Unit,
) {
    val type = when (item.type) {
        MediaType.PHOTO -> Res.string.feed_photo
        MediaType.VIDEO -> Res.string.feed_video
        MediaType.LIVE_PHOTO -> Res.string.feed_live_photo
    }
    val bestId = item.bestCopy.sourceId
    val locations = remember(item.locations, bestId) {
        item.locations.distinctBy { it.sourceId }.sortedBy { it.sourceId != bestId }
    }
    val names = locations.map { it.title }.filter { it.isNotBlank() }.distinct()
    val sources = if (names.isEmpty()) stringResource(Res.string.feed_source_unknown) else names.joinToString()
    val description = stringResource(
        Res.string.feed_asset_description,
        stringResource(type),
        LibraryDateText.day(date),
        sources,
    )
    val shape = PixroostTokens.shapes.small
    val open = if (onOpen == null) Modifier else Modifier.clickable(role = Role.Button) { onOpen(item) }
    Box(
        modifier = modifier.aspectRatio(1f)
            .clip(shape)
            .background(PixroostTokens.colors.line)
            .then(open)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        thumbnail(item, Modifier.matchParentSize())
        if (locations.isNotEmpty()) LibraryTilePlaces(locations, Modifier.padding(PixroostSpacing.space4))
        if (item.type == MediaType.VIDEO) {
            LibraryVideoBadge(item.durationMillis, Modifier.align(Alignment.BottomEnd).padding(PixroostSpacing.space4))
        }
    }
}
