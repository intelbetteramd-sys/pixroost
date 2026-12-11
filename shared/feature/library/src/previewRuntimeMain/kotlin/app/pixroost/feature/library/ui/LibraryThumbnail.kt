package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.sources.previews.domain.PreviewConstants
import app.pixroost.sources.previews.domain.PreviewRequest
import coil3.ImageLoader
import coil3.compose.AsyncImage

/** The caller owns [imageLoader] and its configured preview source resolver. */
@Composable
fun LibraryThumbnail(item: LibraryItem, imageLoader: ImageLoader, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val requestSize = constraints.maxWidth.coerceIn(1, PreviewConstants.MAX_SIDE_PX)
        val request = remember(item.bestCopy, requestSize) { PreviewRequest(item.bestCopy, requestSize) }
        AsyncImage(
            model = request,
            imageLoader = imageLoader,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
