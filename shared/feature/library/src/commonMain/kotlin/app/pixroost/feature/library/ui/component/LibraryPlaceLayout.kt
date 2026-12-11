package app.pixroost.feature.library.ui.component

/** Counts the overflow badge as one of the three allowed marks and fits the available tile width. */
internal object LibraryPlaceLayout {
    fun icons(count: Int, available: Float, markWidth: Float, gap: Float, badgeWidth: (Int) -> Float): Int {
        val maximum = if (count > LibraryGridConstants.MAX_SOURCE_MARKS) {
            LibraryGridConstants.MAX_SOURCE_MARKS - 1
        } else {
            count
        }
        return (maximum downTo 0).first { icons ->
            val hidden = count - icons
            val overflow = if (hidden == 0) 0f else badgeWidth(hidden)
            val gaps = if (hidden == 0) (icons - 1).coerceAtLeast(0) else icons
            icons == 0 || markWidth * icons + gap * gaps + overflow <= available
        }
    }
}
