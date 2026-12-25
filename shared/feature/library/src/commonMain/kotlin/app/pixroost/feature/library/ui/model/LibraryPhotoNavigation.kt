package app.pixroost.feature.library.ui.model

import androidx.compose.ui.input.key.Key
import app.pixroost.feature.library.ui.component.LibraryPhotoConstants
import kotlin.math.abs

internal data class LibraryPhotoNavigation(
    val previous: (() -> Unit)? = null,
    val next: (() -> Unit)? = null,
    val pending: Boolean = false,
    val retry: (() -> Unit)? = null,
) {
    fun move(key: Key): Boolean {
        when (key) {
            Key.DirectionLeft -> previous?.invoke()
            Key.DirectionRight -> next?.invoke()
            else -> return false
        }
        return true
    }

    fun swipe(distance: Float, width: Int) {
        if (abs(distance) >= width * LibraryPhotoConstants.SWIPE_WIDTH) {
            if (distance < 0f) next?.invoke() else previous?.invoke()
        }
    }
}
