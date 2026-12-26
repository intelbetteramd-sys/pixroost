package app.pixroost.feature.library.ui

import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryCursor

internal data class LibraryFeedRead(
    val state: LibraryFeedState,
    val next: LibraryCursor?,
    val window: LibraryFeedWindow,
    val readFor: LibraryCursor? = null,
) {
    /** Called under the controller mutex. The user can scroll while a displaced page is being read. */
    fun followUp(
        load: LibraryFeedLoad,
        current: LibraryFeedState,
        original: LibraryFeedWindow,
    ): LibraryFeedLoad.Refresh? {
        val latest = current.anchor?.cursor
        if (load !is LibraryFeedLoad.Refresh || load.resetPosition || latest == readFor) return null
        val available = state.groups.any { group -> group.items.any { it.assetId == latest?.assetId } }
        return if (available && state.positionVersion == current.positionVersion) {
            null
        } else {
            val start = latest?.let { LibraryFeedWindow.Start.AtAsset(it) } ?: original.start
            LibraryFeedLoad.Refresh(current.filter, LibraryFeedWindow(start))
        }
    }
}
