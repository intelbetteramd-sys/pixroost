package app.pixroost.feature.library.ui

import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryDateGroup
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.library.domain.model.LibraryLocation
import app.pixroost.library.domain.model.LibrarySourceSummary
import app.pixroost.library.domain.model.LibraryTimelineEntry
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

/** Fictional metadata for the packaged illustrations from the approved feed mockup. */
internal object LibraryVisualFixtures {
    private const val ITEMS_PER_DAY = 12
    private const val VIDEO_INTERVAL = 6
    private const val VIDEO_DURATION_MILLIS = 83_000L
    private const val REVISION = "illustration-v1"

    private val photos = listOf(
        "sea", "hills", "cat", "city", "flowers", "family",
        "food", "screen", "snow", "forest", "kid", "sunset",
    )
    private val locations = listOf(
        LibraryLocation(1, SourceKind.DEVICE_GALLERY, "Телефон"),
        LibraryLocation(2, SourceKind.LOCAL_FOLDER, "Домашние фото"),
        LibraryLocation(3, SourceKind.YANDEX_DISK, "Яндекс Диск"),
        LibraryLocation(4, SourceKind.ONEDRIVE, "OneDrive"),
    )
    private val dates = listOf(
        LocalDate(2026, 12, 11),
        LocalDate(2026, 12, 8),
        LocalDate(2026, 11, 24),
        LocalDate(2026, 10, 2),
        null,
    )

    private val allGroups = dates.mapIndexed { dayIndex, date ->
        val items = List(ITEMS_PER_DAY) { index -> item(dayIndex, date, index) }
        LibraryDateGroup(
            date,
            items,
            ITEMS_PER_DAY.toLong(),
            items.count { it.type == MediaType.VIDEO }.toLong(),
        )
    }

    val photosByReference: Map<RemoteRef, String> = allGroups.flatMap(LibraryDateGroup::items)
        .associate { item ->
            val ordinal = dates.size * ITEMS_PER_DAY - item.assetId.toInt()
            val photo = photos[(ordinal + ordinal / ITEMS_PER_DAY) % photos.size]
            item.bestCopy to "photos/ph-$photo.png"
        }

    private val allItems = allGroups.flatMap(LibraryDateGroup::items)

    fun state(filter: LibraryFilter): LibraryFeedState {
        val groups = when (filter) {
            LibraryFilter.All -> allGroups

            LibraryFilter.Videos -> allGroups.map { group ->
                val items = group.items.filter { it.type == MediaType.VIDEO }
                group.copy(items = items, totalCount = items.size.toLong(), videoCount = items.size.toLong())
            }

            else -> error("Unsupported illustration filter: $filter")
        }
        val timeline = groups.groupBy { group -> group.date?.let { LocalDate(it.year, it.month, 1) } }
            .map { (month, monthGroups) ->
                val first = monthGroups.first().items.first()
                LibraryTimelineEntry(
                    monthStart = month,
                    count = monthGroups.sumOf { it.items.size.toLong() },
                    anchorCursor = LibraryCursor(first.takenAt, first.assetId),
                )
            }
        return LibraryFeedState(
            groups = groups,
            timeline = timeline,
            sources = locations.map { place ->
                LibrarySourceSummary(
                    place.sourceId,
                    place.kind,
                    place.title,
                    allItems.count { place in it.locations }.toLong(),
                )
            },
            filter = filter,
            loading = false,
            totalCount = allItems.size.toLong(),
            today = dates.first(),
        )
    }

    private fun item(dayIndex: Int, date: LocalDate?, index: Int): LibraryItem {
        val assetId = (dates.size * ITEMS_PER_DAY - dayIndex * ITEMS_PER_DAY - index).toLong()
        val primary = locations[(dayIndex + index) % locations.size]
        val places = when (index % locations.size) {
            0 -> locations
            1 -> listOf(primary, locations[(dayIndex + index + 1) % locations.size])
            else -> listOf(primary)
        }
        val isVideo = index % VIDEO_INTERVAL == 2
        return LibraryItem(
            assetId = assetId,
            type = if (isVideo) MediaType.VIDEO else MediaType.PHOTO,
            takenAt = date?.atStartOfDayIn(TimeZone.UTC),
            width = 320,
            height = 320,
            durationMillis = VIDEO_DURATION_MILLIS.takeIf { isVideo },
            bestCopy = RemoteRef(primary.sourceId, assetId.toString(), REVISION),
            locations = places,
        )
    }
}
