package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.photo_scale
import app.pixroost.feature.library.ui.model.LibraryPhotoNavigation
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
internal fun LibraryZoomImage(
    bitmap: ImageBitmap,
    label: String,
    zoom: LibraryPhotoZoom,
    navigation: LibraryPhotoNavigation,
    modifier: Modifier = Modifier,
) {
    val currentNavigation = rememberUpdatedState(navigation)
    val percent = (zoom.scale * LibraryPhotoConstants.PERCENT).roundToInt()
    val description = stringResource(Res.string.photo_scale, "$percent%")
    Image(
        bitmap,
        label,
        modifier.fillMaxSize().testTag("library-photo-image").semantics { stateDescription = description }
            .clipToBounds().onSizeChanged(
                zoom::resize,
            ).libraryPhotoSwipe(zoom, currentNavigation).libraryPhotoGestures(zoom)
            .graphicsLayer {
                scaleX = zoom.scale
                scaleY = zoom.scale
                translationX = zoom.offset.x
                translationY = zoom.offset.y
            },
        contentScale = ContentScale.Fit,
    )
}
