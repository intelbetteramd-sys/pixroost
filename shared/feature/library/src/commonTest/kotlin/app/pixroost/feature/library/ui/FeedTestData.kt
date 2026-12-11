package app.pixroost.feature.library.ui

import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryDateGroup
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.library.domain.model.LibraryPage
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.datetime.LocalDate

internal object FeedTestData {
    val january = LocalDate(2025, 1, 1)
    val february = LocalDate(2025, 2, 1)

    fun item(id: Long) = LibraryItem(
        assetId = id,
        type = MediaType.PHOTO,
        takenAt = null,
        width = null,
        height = null,
        durationMillis = null,
        bestCopy = RemoteRef(1, id.toString()),
    )

    fun page(day: LocalDate?, vararg ids: Long, next: LibraryCursor? = null) =
        LibraryPage(listOf(LibraryDateGroup(day, ids.map(::item))), next)
}
