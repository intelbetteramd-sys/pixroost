package app.pixroost.feature.library.ui.component

import app.pixroost.library.domain.model.LibraryLocation
import app.pixroost.sources.api.domain.model.SourceKind

/** Stable copy order shared by the decorative marks and the spoken source list. */
internal object LibraryPlaceOrder {
    fun sorted(locations: List<LibraryLocation>): List<LibraryLocation> =
        locations.distinctBy { it.sourceId }.sortedWith(
            compareBy<LibraryLocation> { rank(it.kind) }.thenBy { it.kind.ordinal }.thenBy { it.sourceId },
        )

    private fun rank(kind: SourceKind): Int = when (kind) {
        SourceKind.PIXROOST_ARCHIVE -> 0
        SourceKind.LOCAL_FOLDER -> 1
        SourceKind.DEVICE_GALLERY -> LibraryGridConstants.PHONE_MARK_RANK
        else -> 2
    }
}
