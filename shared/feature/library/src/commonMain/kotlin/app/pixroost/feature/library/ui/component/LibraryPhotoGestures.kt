package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.pow

internal fun Modifier.libraryPhotoGestures(zoom: LibraryPhotoZoom): Modifier = pointerInput(zoom) {
    detectTapGestures(onDoubleTap = zoom::toggle)
}.pointerInput(zoom) {
    detectTransformGestures { centroid, pan, factor, _ ->
        zoom.transform(factor, centroid, pan)
    }
}.pointerInput(zoom) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type == PointerEventType.Scroll) {
                val change = event.changes.first()
                val delta = change.scrollDelta.y
                if (delta != 0f) {
                    zoom.transform(LibraryPhotoConstants.WHEEL_STEP.pow(-delta), change.position)
                    change.consume()
                }
            }
        }
    }
}
