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
    var dayItems = last?.items?.toMutableList() ?: mutableListOf()
    for (group in incoming) {
        val unique = group.items.filter { seen.add(it.assetId) }
        if (unique.isEmpty()) continue
        if (date != group.date && dayItems.isNotEmpty()) {
            merged.add(LibraryDateGroup(date, dayItems))
            dayItems = mutableListOf()
        }
        date = group.date
        dayItems.addAll(unique)
    }
    if (dayItems.isNotEmpty()) merged.add(LibraryDateGroup(date, dayItems))
    return merged
}
