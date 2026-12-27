package app.pixroost.feature.library.ui

import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryCursor

internal data class LibraryFeedRead(
    val state: LibraryFeedState,
    val next: LibraryCursor?,
    val window: LibraryFeedWindow,
    val readFor: LibraryCursor? = null,
    val version: LibraryFeedVersion? = null,
) {
    /** Called under the controller mutex. The user can scroll while a displaced page is being read. */
    fun followUp(
        load: LibraryFeedLoad,
        current: LibraryFeedState,
        original: LibraryFeedWindow,
    ): LibraryFeedLoad.Refresh? {
        val latest = current.anchor?.cursor
        val available = latest != null && state.groups.any { group ->
            group.items.any { it.assetId == latest.assetId }
        }
        if (droppedViewport(load, latest, available, original)) return LibraryFeedLoad.Refresh(current.filter, original)
        return when {
            load !is LibraryFeedLoad.Refresh || load.resetPosition || latest == readFor -> null

            available && state.positionVersion == current.positionVersion -> null

            else -> {
                val start = latest?.let { LibraryFeedWindow.Start.AtAsset(it) } ?: original.start
                LibraryFeedLoad.Refresh(current.filter, LibraryFeedWindow(start))
            }
        }
    }

    // A fast direction reversal can move the viewport to the page about to be dropped.
    private fun droppedViewport(
        load: LibraryFeedLoad,
        latest: LibraryCursor?,
        available: Boolean,
        original: LibraryFeedWindow,
    ): Boolean {
        val extension = when (load) {
            is LibraryFeedLoad.Extend -> load
            is LibraryFeedLoad.Refresh -> load.extend
            is LibraryFeedLoad.Seek -> null
        } ?: return false
        val returnedToTop = latest == null && extension.origin != null && window.start != original.start
        return returnedToTop || (latest != null && latest != extension.origin && !available)
    }
}
