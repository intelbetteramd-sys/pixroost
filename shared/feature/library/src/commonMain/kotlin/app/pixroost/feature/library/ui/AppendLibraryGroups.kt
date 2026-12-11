package app.pixroost.feature.library.ui

import app.pixroost.library.domain.model.LibraryDateGroup

/** Merges adjacent days and drops repeated IDs when capture times change between keyset reads. */
internal fun appendLibraryGroups(
    previous: List<LibraryDateGroup>,
    incoming: List<LibraryDateGroup>,
): List<LibraryDateGroup> {
    val seen = hashSetOf<Long>()
    previous.forEach { group -> group.items.forEach { seen.add(it.assetId) } }
    val merged = previous.toMutableList()
    val last = merged.removeLastOrNull()
    var date = last?.date
    var totalCount = last?.totalCount
    var videoCount = last?.videoCount
    var dayItems = last?.items?.toMutableList() ?: mutableListOf()
    for (group in incoming) {
        val unique = group.items.filter { seen.add(it.assetId) }
        if (date == group.date) totalCount = group.totalCount ?: totalCount
        if (date == group.date) videoCount = group.videoCount ?: videoCount
        if (unique.isEmpty()) continue
        if (date != group.date) {
            if (dayItems.isNotEmpty()) merged.add(LibraryDateGroup(date, dayItems, totalCount, videoCount))
            dayItems = mutableListOf()
            totalCount = group.totalCount
            videoCount = group.videoCount
        }
        date = group.date
        dayItems.addAll(unique)
    }
    if (dayItems.isNotEmpty()) merged.add(LibraryDateGroup(date, dayItems, totalCount, videoCount))
    return merged
}
