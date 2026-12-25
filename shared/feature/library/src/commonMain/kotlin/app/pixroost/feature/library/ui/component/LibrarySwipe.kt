package app.pixroost.feature.library.ui.component

import androidx.compose.ui.input.pointer.PointerInputChange
import kotlin.math.abs

/** Lock the initial direction after touch slop. Reject a second pointer for the entire gesture. */
internal class LibrarySwipe(private val first: PointerInputChange, private val slop: Float) {
    private var horizontal = false

    fun accepts(point: PointerInputChange): Boolean {
        val tracked = point.id == first.id && !point.isConsumed
        val delta = point.position - first.position
        val dominant = abs(delta.x) > abs(delta.y) * LibraryPhotoConstants.SWIPE_DOMINANCE
        if (!horizontal && delta.getDistance() > slop) {
            if (!dominant) return false
            horizontal = true
        }
        return tracked && (point.pressed || (horizontal && dominant))
    }
}
