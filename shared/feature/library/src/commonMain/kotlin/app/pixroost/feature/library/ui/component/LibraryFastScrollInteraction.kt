package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

internal class LibraryFastScrollInteraction {
    var draggedIndex by mutableStateOf<Int?>(null)
        private set
    var origin by mutableStateOf<Float?>(null)
        private set
    var expanded by mutableStateOf(false)
    var focused by mutableStateOf(false)

    fun begin(offset: Float, y: Float, height: Float, lastIndex: Int) {
        origin = offset
        move(y, height, lastIndex)
    }

    fun move(y: Float, height: Float, lastIndex: Int) {
        val fraction = ((y + (origin ?: 0f)) / height.coerceAtLeast(1f)).coerceIn(0f, 1f)
        draggedIndex = (fraction * lastIndex).roundToInt()
    }

    fun cancel() {
        draggedIndex = null
        origin = null
    }

    fun finish(onSelect: (Int) -> Unit) {
        val target = draggedIndex
        cancel()
        if (target != null) onSelect(target)
    }
}
