package app.pixroost.app.ui.component

/** Skia may omit a discretionary hyphen; materialize it only at a measured, localized break. */
internal object NavigationLabelLines {
    fun wrap(marked: String, fits: (String) -> Boolean): String {
        val syllables = marked.split('\u00AD')
        val lines = mutableListOf<String>()
        var start = 0
        while (start < syllables.size) {
            val remaining = syllables.subList(start, syllables.size).joinToString("")
            if (fits(remaining)) {
                lines.add(remaining)
                break
            }
            val end = (start + 1 until syllables.size).lastOrNull { end ->
                fits(syllables.subList(start, end).joinToString("") + "-")
            } ?: (start + 1)
            val suffix = if (end < syllables.size) "-" else ""
            lines.add(syllables.subList(start, end).joinToString("") + suffix)
            start = end
        }
        return lines.joinToString("\n")
    }
}
