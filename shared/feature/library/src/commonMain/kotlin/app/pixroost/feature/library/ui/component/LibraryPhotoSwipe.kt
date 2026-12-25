package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import app.pixroost.feature.library.ui.model.LibraryPhotoNavigation

/** Observe the initial pass without consuming the moves needed by pinch, drag and double tap. */
internal fun Modifier.libraryPhotoSwipe(zoom: LibraryPhotoZoom, navigation: State<LibraryPhotoNavigation>): Modifier =
    pointerInput(zoom) {
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (first.type != PointerType.Touch || zoom.scale != 1f) return@awaitEachGesture
            val swipe = LibrarySwipe(first, viewConfiguration.touchSlop)
            do {
                val point = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                if (point != null && zoom.scale == 1f && swipe.accepts(point)) {
                    if (point.changedToUp()) navigation.value.swipe(point.position.x - first.position.x, size.width)
                } else {
                    break
                }
            } while (point.pressed)
        }
    }
